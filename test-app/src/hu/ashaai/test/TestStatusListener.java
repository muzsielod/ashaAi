package hu.ashaai.test;

/** Receives diagnostic status updates from optional test modules. */
public interface TestStatusListener {
    void onTestStatus(String status, String detail);
}
