package hu.ashaai.app;

import javax.microedition.rms.RecordStore;

/**
 * Local-only API key persistence using the MIDP Record Management System.
 * RecordStore is not an encrypted credential store.
 */
public final class ApiKeyStore {
    private static final String STORE_NAME = "AshaAISettings";

    private ApiKeyStore() { }

    public static String load() {
        RecordStore store = null;
        try {
            store = RecordStore.openRecordStore(STORE_NAME, false);
            if (store.getNumRecords() < 1) return null;
            byte[] value = store.getRecord(1);
            if (value == null || value.length == 0) return null;
            return new String(value, "UTF-8");
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (store != null) {
                try { store.closeRecordStore(); } catch (Throwable ignored) { }
            }
        }
    }

    public static void save(String value) throws Exception {
        RecordStore store = null;
        try {
            store = RecordStore.openRecordStore(STORE_NAME, true);
            byte[] bytes = value.getBytes("UTF-8");
            if (store.getNumRecords() == 0) {
                store.addRecord(bytes, 0, bytes.length);
            } else {
                store.setRecord(1, bytes, 0, bytes.length);
            }
        } finally {
            if (store != null) {
                try { store.closeRecordStore(); } catch (Throwable ignored) { }
            }
        }
    }

    public static void clear() {
        try {
            RecordStore.deleteRecordStore(STORE_NAME);
        } catch (Throwable ignored) {
            // Already absent or unavailable; there is no saved key to load.
        }
    }
}
