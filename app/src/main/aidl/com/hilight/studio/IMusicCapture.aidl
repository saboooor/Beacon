package com.hilight.studio;

/** Only eight band magnitudes cross this binder. Shizuku owns the service lifetime. */
interface IMusicCapture {
    boolean start() = 0;
    float[] readBands() = 1;
    void destroy() = 16777114;
}
