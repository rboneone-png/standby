package io.github.rboneone.standby;

interface IDumpService {
    void destroy() = 16777114; // Shizuku 保留的結束代碼
    ParcelFileDescriptor dump(int which) = 1;
}
