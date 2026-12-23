const GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
const TEXT_MODEL = "gemini-3.8-flash";
const TTS_MODEL = "gemini-3.8-flash-tts";
const MAX_AUDIO_BYTES = 256 * 1024;
const MAX_TTS_BYTES = 512 * 1024;

const SUPPORTED_AUDIO_TYPES = [
  "audio/x-aac",
  "audio/flac",
  "audio/mp3",
  "audio/mpeg",
  "audio/mpga",
  "audio/m4a",
  "audio/mp4",
  "audio/ogg",
  "audio/pcm",
  "audio/wav",
  "audio/webm"
];

function jsonResponse(status, value) {
  return new Response(JSON.stringify(value), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store, max-age=0",
      "X-Content-Type-Options": "nosniff"
    }
  });
}

function constantTimeEqual(left, right) {
  if (typeof left !== "string" || typeof right !== "string") return false;
  let difference = left.length ^ right.length;
  const length = Math.max(left.length, right.length);
  for (let i = 0; i < length; i++) {
    const a = i < left.length ? left.charCodeAt(i) : 0;
    const b = i < right.length ? right.charCodeAt(i) : 0;
    difference |= a ^ b;
  }
  return difference === 0;
}

function encodeBase64(bytes) {
  let binary = "";
  const chunkSize = 0x8000;
  for (let offset = 0; offset < bytes.length; offset += chunkSize) {
    const end = Math.min(offset + chunkSize, bytes.length);
    for (let i = offset; i < end; i++) binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

function decodeBase64(value) {
  const binary = atob(value);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

async function geminiGenerate(env, model, body) {
  if (!env.GEMINI_API_KEY) {
    return { ok: false, status: 503, detail: "GEMINI_API_KEY_NOT_CONFIGURED" };
  }

  const response = await fetch(
    GEMINI_BASE + model + ":generateContent",
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": env.GEMINI_API_KEY
      },
      body: JSON.stringify(body)
    }
  );

  if (!response.ok) {
    const detail = await response.text();
    return {
      ok: false,
      status: 502,
      detail: "GEMINI_UPSTREAM_HTTP_" + response.status + ": " + detail.slice(0, 500)
    };
  }
  return { ok: true, data: await response.json() };
}

async function speakText(env, text) {
  const body = {
    contents: [{
      role: "user",
      parts: [{
        text: text,
        speechMetadata: {
          style: "Warm, playful, gentle Hungarian speech. Clear pronunciation, friendly and reassuring, moderate pace, like a kind story companion speaking to a child."
        }
      }]
    }],
    generationConfig: {
      responseModalities: ["AUDIO"],
      speechConfig: {
        voiceConfig: { voice: "Leda" }
      }
    }
  };

  const result = await geminiGenerate(env, TTS_MODEL, body);
  if (!result.ok) {
    return jsonResponse(result.status, {
      error: "speech_generation_failed",
      detail: result.detail
    });
  }

  const parts = result.data &&
    result.data.candidates &&
    result.data.candidates[0] &&
    result.data.candidates[0].content &&
    result.data.candidates[0].content.parts;

  let encodedAudio = null;
  if (parts) {
    for (let i = 0; i < parts.length; i++) {
      if (parts[i].inlineData && parts[i].inlineData.data) {
        encodedAudio = parts[i].inlineData.data;
        break;
      }
    }
  }

  if (!encodedAudio) {
    return jsonResponse(502, { error: "gemini_returned_no_audio" });
  }

  const audio = decodeBase64(encodedAudio);
  if (audio.length === 0 || audio.length > MAX_TTS_BYTES) {
    return jsonResponse(502, { error: "speech_response_size_invalid" });
  }

  return new Response(audio, {
    status: 200,
    headers: {
      "Content-Type": "audio/wav",
      "Content-Length": String(audio.length),
      "Cache-Control": "no-store, max-age=0",
      "X-Content-Type-Options": "nosniff"
    }
  });
}

async function handleAsk(request, env) {
  const rawType = request.headers.get("Content-Type") || "";
  const mimeType = rawType.split(";")[0].trim().toLowerCase();
  if (SUPPORTED_AUDIO_TYPES.indexOf(mimeType) < 0) {
    return jsonResponse(415, {
      error: "unsupported_audio_format",
      received: mimeType,
      supported: SUPPORTED_AUDIO_TYPES
    });
  }

  const announcedLength = parseInt(request.headers.get("Content-Length") || "0", 10);
  if (announcedLength > MAX_AUDIO_BYTES) {
    return jsonResponse(413, { error: "audio_too_large" });
  }

  const audio = new Uint8Array(await request.arrayBuffer());
  if (audio.length === 0) return jsonResponse(400, { error: "empty_audio" });
  if (audio.length > MAX_AUDIO_BYTES) {
    return jsonResponse(413, { error: "audio_too_large" });
  }

  const prompt = [
    "You are AshaAI, a friendly Hungarian voice assistant for a child.",
    "Listen to the attached Hungarian audio question.",
    "Answer in Hungarian, using simple words and at most two short sentences.",
    "Be warm, accurate and age-appropriate.",
    "Do not give dangerous instructions. For risky situations, tell the child to ask a trusted adult.",
    "If the audio is unclear, say briefly that you did not understand and ask them to repeat."
  ].join(" ");

  const requestBody = {
    contents: [{
      role: "user",
      parts: [
        { text: prompt },
        {
          inlineData: {
            mimeType: mimeType,
            data: encodeBase64(audio)
          }
        }
      ]
    }],
    generationConfig: {
      maxOutputTokens: 120,
      temperature: 0.4
    }
  };

  const result = await geminiGenerate(env, TEXT_MODEL, requestBody);
  if (!result.ok) {
    return jsonResponse(result.status, {
      error: "audio_understanding_failed",
      detail: result.detail
    });
  }

  const parts = result.data &&
    result.data.candidates &&
    result.data.candidates[0] &&
    result.data.candidates[0].content &&
    result.data.candidates[0].content.parts;

  let answer = "";
  if (parts) {
    for (let i = 0; i < parts.length; i++) {
      if (typeof parts[i].text === "string") answer += parts[i].text;
    }
  }
  answer = answer.replace(/\s+/g, " ").trim().slice(0, 500);
  if (!answer) return jsonResponse(502, { error: "gemini_returned_no_text" });

  return speakText(env, answer);
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname === "/health" && request.method === "GET") {
      return jsonResponse(200, {
        ok: true,
        service: "ashaai",
        version: "0.1.0"
      });
    }

    if (url.pathname !== "/v1/hello" && url.pathname !== "/v1/ask") {
      return jsonResponse(404, { error: "not_found" });
    }
    if (request.method !== "POST") {
      return jsonResponse(405, { error: "method_not_allowed" });
    }

    if (!env.ASHA_DEVICE_TOKEN) {
      return jsonResponse(503, { error: "device_auth_not_configured" });
    }
    const supplied = request.headers.get("Authorization") || "";
    if (!constantTimeEqual(supplied, "Bearer " + env.ASHA_DEVICE_TOKEN)) {
      return jsonResponse(401, { error: "unauthorized" });
    }

    if (url.pathname === "/v1/hello") {
      return speakText(env,
        "Szia! Én vagyok AshaAI. Örülök, hogy hallak! Mit szeretnél kérdezni?");
    }

    return handleAsk(request, env);
  }
};
