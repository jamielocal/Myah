#pragma once
#include <windows.h>

struct NativeRequest {
    DWORD version = 1;
    wchar_t agentJar[32768] = {};
    wchar_t options[32768] = {};
    char property[128] = {};
    char requestId[37] = {};
    char output[262144] = {};
    DWORD result = 1;
};
