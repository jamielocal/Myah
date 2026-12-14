#include "NativeRequest.h"
#include <tlhelp32.h>
#include <objbase.h>
#include <filesystem>
#include <cstring>
#include <iostream>
#include <memory>
#include <stdexcept>
#include <string>

struct Handle {
    HANDLE value;
    explicit Handle(HANDLE handle) : value(handle) { }
    ~Handle() { if (value && value != INVALID_HANDLE_VALUE) CloseHandle(value); }
    Handle(const Handle&) = delete;
    Handle& operator=(const Handle&) = delete;
};

struct OperationError : std::runtime_error {
    explicit OperationError(const char* message) : std::runtime_error(message) { }
};

struct RemoteMemory {
    HANDLE process;
    void* value;
    bool inUse = false;
    RemoteMemory(HANDLE target, size_t size) : process(target),
        value(VirtualAllocEx(target, nullptr, size, MEM_COMMIT | MEM_RESERVE, PAGE_READWRITE)) { }
    ~RemoteMemory() { if (value && !inUse) VirtualFreeEx(process, value, 0, MEM_RELEASE); }
    RemoteMemory(const RemoteMemory&) = delete;
    RemoteMemory& operator=(const RemoteMemory&) = delete;
};

static void require(bool condition, const char* message) {
    if (!condition) throw OperationError(message);
}

static uintptr_t moduleBase(DWORD pid, const std::wstring& name, bool fullPath) {
    Handle snapshot(CreateToolhelp32Snapshot(TH32CS_SNAPMODULE | TH32CS_SNAPMODULE32, pid));
    require(snapshot.value != INVALID_HANDLE_VALUE, "Could not inspect target modules (use the same Windows user and architecture)");
    MODULEENTRY32W entry = {};
    entry.dwSize = sizeof(entry);
    if (Module32FirstW(snapshot.value, &entry)) do {
        if (_wcsicmp(fullPath ? entry.szExePath : entry.szModule, name.c_str()) == 0) {
            return reinterpret_cast<uintptr_t>(entry.modBaseAddr);
        }
    } while (Module32NextW(snapshot.value, &entry));
    return 0;
}

static void remoteCall(HANDLE process, uintptr_t function, RemoteMemory& argument, DWORD timeout) {
    Handle thread(CreateRemoteThread(process, nullptr, 0, reinterpret_cast<LPTHREAD_START_ROUTINE>(function), argument.value, 0, nullptr));
    require(thread.value != nullptr, "Could not start the native loader thread");
    argument.inUse = true;
    DWORD waited = WaitForSingleObject(thread.value, timeout);
    if (waited == WAIT_OBJECT_0) argument.inUse = false;
    // Do not terminate a JVM thread or free its input while it may still be executing.
    require(waited == WAIT_OBJECT_0, "Native loader timed out; its worker may still be running. Do not retry until it finishes.");
}

static std::wstring absoluteFile(const wchar_t* path) {
    std::filesystem::path file = std::filesystem::canonical(path);
    require(std::filesystem::is_regular_file(file), "A loader input is not a regular file");
    return file.wstring();
}

int wmain(int argc, wchar_t** argv) {
    try {
        require((argc == 4 && (wcscmp(argv[3], L"--probe") == 0 || wcscmp(argv[3], L"--open-gui") == 0 || wcscmp(argv[3], L"--test-modules") == 0 || wcscmp(argv[3], L"--prepare-test-world") == 0 || wcscmp(argv[3], L"--cosmetics") == 0))
            || (argc == 5 && (wcscmp(argv[3], L"--mod") == 0 || wcscmp(argv[3], L"--test-gameplay") == 0 || wcscmp(argv[3], L"--list-types") == 0 || wcscmp(argv[3], L"--cosmetics") == 0)),
            "Usage: myah-native-loader.exe <pid> <agent.jar> --probe | --open-gui | --test-modules | --list-types <needle> | --cosmetics <on|off> | --mod <myah.jar>");
        std::wstring pidText(argv[1]);
        require(!pidText.empty() && pidText.find_first_not_of(L"0123456789") == std::wstring::npos, "PID must be a positive integer");
        unsigned long long number = std::stoull(pidText);
        require(number > 0 && number <= MAXDWORD && number != GetCurrentProcessId(), "Invalid target PID");
        DWORD pid = static_cast<DWORD>(number);
        auto request = std::make_unique<NativeRequest>();
        std::wstring agent = absoluteFile(argv[2]);
        require(agent.find(L'=') == std::wstring::npos && agent.size() < 32768, "The agent jar path is unsupported");
        wcscpy_s(request->agentJar, agent.c_str());
        if (wcscmp(argv[3], L"--probe") == 0 || wcscmp(argv[3], L"--test-modules") == 0 || wcscmp(argv[3], L"--prepare-test-world") == 0 || wcscmp(argv[3], L"--test-gameplay") == 0 || wcscmp(argv[3], L"--list-types") == 0 || wcscmp(argv[3], L"--cosmetics") == 0) {
            GUID id;
            require(SUCCEEDED(CoCreateGuid(&id)), "Could not create a probe request ID");
            sprintf_s(request->requestId, "%08lx-%04x-%04x-%02x%02x-%02x%02x%02x%02x%02x%02x",
                id.Data1, id.Data2, id.Data3, id.Data4[0], id.Data4[1], id.Data4[2], id.Data4[3], id.Data4[4], id.Data4[5], id.Data4[6], id.Data4[7]);
            const char* command = wcscmp(argv[3], L"--probe") == 0 ? "myah:lunar-probe:"
                : wcscmp(argv[3], L"--test-modules") == 0 ? "myah:lunar-test-modules:"
                : wcscmp(argv[3], L"--list-types") == 0 ? "myah:lunar-probe:names:"
                : wcscmp(argv[3], L"--cosmetics") == 0 ? "myah:lunar-cosmetics:"
                : wcscmp(argv[3], L"--test-gameplay") == 0 ? "myah:lunar-test-gameplay:" : "myah:lunar-prepare-world:";
            std::string options = std::string(command) + request->requestId;
            std::wstring wideOptions(options.begin(), options.end());
            if (wcscmp(argv[3], L"--test-gameplay") == 0) wideOptions += L":" + absoluteFile(argv[4]);
            if (wcscmp(argv[3], L"--list-types") == 0) wideOptions += L":" + std::wstring(argv[4]);
            if (wcscmp(argv[3], L"--cosmetics") == 0) {
                require(argc == 5 && (wcscmp(argv[4], L"on") == 0 || wcscmp(argv[4], L"off") == 0), "--cosmetics requires on or off");
                wideOptions += L":" + std::wstring(argv[4]);
            }
            require(wideOptions.size() < 32768, "The diagnostic request is too long");
            wcscpy_s(request->options, wideOptions.c_str());
            strcpy_s(request->property, "myah.attach.lunar.report");
        } else if (wcscmp(argv[3], L"--open-gui") == 0) {
            wcscpy_s(request->options, L"myah:lunar-open-gui");
            strcpy_s(request->property, "myah.lunar.guiRequest");
        } else {
            std::wstring mod = absoluteFile(argv[4]);
            require(mod.size() < 32768, "The mod jar path is too long");
            wcscpy_s(request->options, mod.c_str());
            strcpy_s(request->property, "myah.attach.status");
        }

        Handle process(OpenProcess(PROCESS_CREATE_THREAD | PROCESS_QUERY_INFORMATION | PROCESS_VM_OPERATION
            | PROCESS_VM_READ | PROCESS_VM_WRITE | SYNCHRONIZE, FALSE, pid));
        require(process.value != nullptr, "Could not open the selected JVM (use the same Windows user)");
        wchar_t image[32768];
        DWORD imageSize = 32768;
        require(QueryFullProcessImageNameW(process.value, 0, image, &imageSize) != FALSE, "Could not identify the selected process");
        std::wstring filename = std::filesystem::path(image).filename().wstring();
        require(_wcsicmp(filename.c_str(), L"java.exe") == 0 || _wcsicmp(filename.c_str(), L"javaw.exe") == 0,
            "The selected process is not a Java executable");
        USHORT processMachine = 0, nativeMachine = 0;
        require(IsWow64Process2(process.value, &processMachine, &nativeMachine) != FALSE
            && processMachine == IMAGE_FILE_MACHINE_UNKNOWN && nativeMachine == IMAGE_FILE_MACHINE_AMD64,
            "The native loader requires an x64 JVM on x64 Windows");
        require(moduleBase(pid, L"jvm.dll", false) != 0, "The selected Java process has no loaded JVM");

        wchar_t self[32768];
        DWORD selfSize = GetModuleFileNameW(nullptr, self, 32768);
        require(selfSize > 0 && selfSize < 32768, "Could not resolve the native loader directory");
        std::wstring payload = absoluteFile((std::filesystem::path(self).parent_path() / L"myah-native-agent.dll").c_str());
        HMODULE localPayload = LoadLibraryExW(payload.c_str(), nullptr, DONT_RESOLVE_DLL_REFERENCES);
        require(localPayload != nullptr, "Could not inspect the native agent DLL");
        auto entry = GetProcAddress(localPayload, "MyahNativeEntry");
        uintptr_t entryOffset = reinterpret_cast<uintptr_t>(entry) - reinterpret_cast<uintptr_t>(localPayload);
        FreeLibrary(localPayload);
        require(entry != nullptr, "The native agent DLL has no Myah entry point");

        HMODULE kernel = GetModuleHandleW(L"kernel32.dll");
        auto loadLibrary = GetProcAddress(kernel, "LoadLibraryW");
        HMODULE functionOwner = nullptr;
        require(loadLibrary && GetModuleHandleExW(GET_MODULE_HANDLE_EX_FLAG_FROM_ADDRESS | GET_MODULE_HANDLE_EX_FLAG_UNCHANGED_REFCOUNT,
            reinterpret_cast<LPCWSTR>(loadLibrary), &functionOwner), "Could not resolve the Windows library loader");
        wchar_t ownerPath[32768];
        require(GetModuleFileNameW(functionOwner, ownerPath, 32768) != 0, "Could not identify the Windows library loader module");
        uintptr_t remoteOwner = moduleBase(pid, std::filesystem::path(ownerPath).filename().wstring(), false);
        require(remoteOwner != 0, "The target is missing the Windows library loader module");
        uintptr_t remoteLoadLibrary = remoteOwner + reinterpret_cast<uintptr_t>(loadLibrary) - reinterpret_cast<uintptr_t>(functionOwner);

        uintptr_t remotePayload = moduleBase(pid, payload, true);
        if (!remotePayload) {
            RemoteMemory remotePath(process.value, (payload.size() + 1) * sizeof(wchar_t));
            require(remotePath.value != nullptr, "Could not allocate the native agent path");
            require(WriteProcessMemory(process.value, remotePath.value, payload.c_str(), (payload.size() + 1) * sizeof(wchar_t), nullptr) != FALSE,
                "Could not transfer the native agent path");
            remoteCall(process.value, remoteLoadLibrary, remotePath, 15000);
            remotePayload = moduleBase(pid, payload, true);
        }
        require(remotePayload != 0, "Windows did not load the native agent DLL");

        RemoteMemory remoteRequest(process.value, sizeof(NativeRequest));
        require(remoteRequest.value != nullptr, "Could not allocate the agent request");
        require(WriteProcessMemory(process.value, remoteRequest.value, request.get(), sizeof(NativeRequest), nullptr) != FALSE,
            "Could not transfer the agent request");
        remoteCall(process.value, remotePayload + entryOffset, remoteRequest, 90000);
        require(ReadProcessMemory(process.value, remoteRequest.value, request.get(), sizeof(NativeRequest), nullptr) != FALSE,
            "Could not read the agent report");
        require(std::memchr(request->output, '\0', sizeof(request->output)) != nullptr, "The agent report is not terminated");
        std::cout << request->output << std::endl;
        return request->result == 0 ? 0 : 1;
    } catch (const OperationError& failure) {
        std::cerr << failure.what() << std::endl;
        return 1;
    } catch (const std::exception&) {
        // Filesystem exceptions can contain user paths. Print only constant operation errors below.
        std::cerr << "Native loader failed; verify the PID, input files, matching architecture and access permissions." << std::endl;
        return 1;
    }
}
