#include "NativeRequest.h"
#include <jni.h>
#include <string>
#include <cstring>

static DWORD fail(NativeRequest* request, const char* message) {
    strcpy_s(request->output, message);
    request->result = 1;
    return 1;
}

static bool javaFailed(JNIEnv* env) {
    if (!env->ExceptionCheck()) return false;
    // Exception messages can contain game/account data.
    env->ExceptionClear();
    return true;
}

static DWORD runAgent(NativeRequest* request, JavaVM* vm, JNIEnv* env, HMODULE jvm) {
    wchar_t jvmPath[32768];
    DWORD size = GetModuleFileNameW(jvm, jvmPath, 32768);
    if (!size || size >= 32768) return fail(request, "Could not resolve the target JVM library");
    std::wstring bin(jvmPath);
    bin = bin.substr(0, bin.find_last_of(L"\\/"));
    bin = bin.substr(0, bin.find_last_of(L"\\/"));
    std::wstring instrumentPath = bin + L"\\instrument.dll";
    HMODULE instrument = GetModuleHandleW(instrumentPath.c_str());
    if (!instrument) instrument = LoadLibraryW(instrumentPath.c_str());
    if (!instrument) return fail(request, "Could not load the target JVM instrumentation library");
    // Keep this module loaded: instrumentation callbacks outlive this request.
    using OnAttach = jint (JNICALL*)(JavaVM*, char*, void*);
    auto onAttach = reinterpret_cast<OnAttach>(GetProcAddress(instrument, "Agent_OnAttach"));
    if (!onAttach) return fail(request, "The target JVM has no native agent entry point");

    // Java 9+ resolves java.instrument before starting a Java agent. Java 8 has no module layer.
    jclass modules = env->FindClass("jdk/internal/module/Modules");
    if (modules) {
        jmethodID loadModule = env->GetStaticMethodID(modules, "loadModule", "(Ljava/lang/String;)Ljava/lang/Module;");
        if (!loadModule || javaFailed(env)) return fail(request, "Could not resolve the instrumentation module loader");
        jstring name = env->NewStringUTF("java.instrument");
        if (!name || javaFailed(env)) return fail(request, "Could not allocate the instrumentation module name");
        env->CallStaticObjectMethod(modules, loadModule, name);
        if (javaFailed(env)) return fail(request, "Could not resolve java.instrument in the target JVM");
    } else {
        if (!javaFailed(env)) return fail(request, "Could not inspect the JVM module layer");
    }

    std::wstring source(request->agentJar);
    std::wstring argument = source + L"=myah:source:" + std::to_wstring(source.size()) + L":" + source + request->options;
    jstring javaArgument = env->NewString(reinterpret_cast<const jchar*>(argument.data()), static_cast<jsize>(argument.size()));
    if (!javaArgument || javaFailed(env)) return fail(request, "Could not allocate the agent request");
    const char* encoded = env->GetStringUTFChars(javaArgument, nullptr);
    if (!encoded || javaFailed(env)) return fail(request, "Could not encode the agent request");
    std::string mutableArgument(encoded);
    env->ReleaseStringUTFChars(javaArgument, encoded);
    jint agentResult = onAttach(vm, &mutableArgument[0], nullptr);
    if (javaFailed(env) || agentResult != JNI_OK) {
        sprintf_s(request->output, "Native Java agent initialization failed (code %d); check [MYAH ATTACH] in the client log", agentResult);
        request->result = 1;
        return 1;
    }

    jclass system = env->FindClass("java/lang/System");
    if (!system || javaFailed(env)) return fail(request, "Could not read the agent completion status");
    jmethodID getProperty = env->GetStaticMethodID(system, "getProperty", "(Ljava/lang/String;)Ljava/lang/String;");
    if (!getProperty || javaFailed(env)) return fail(request, "Could not resolve the agent completion accessor");
    jstring property = env->NewStringUTF(request->property);
    if (!property || javaFailed(env)) return fail(request, "Could not allocate the completion property name");
    auto value = static_cast<jstring>(env->CallStaticObjectMethod(system, getProperty, property));
    if (javaFailed(env) || !value) return fail(request, "The Java agent returned no completion report");
    const char* report = env->GetStringUTFChars(value, nullptr);
    if (!report || javaFailed(env)) return fail(request, "Could not read the completion report");
    std::string text(report);
    env->ReleaseStringUTFChars(value, report);
    if (request->requestId[0]) {
        std::string prefix = std::string(request->requestId) + "\n";
        if (text.compare(0, prefix.size(), prefix) != 0) return fail(request, "The probe report belongs to a different request");
        text.erase(0, prefix.size());
    } else if (text != "ready" && text != "waiting" && text != "unsupported-lunar" && text != "restart-required" && text != "failed") {
        return fail(request, "The Java agent returned an unknown initialization status");
    }
    if (text.empty() || text.size() >= sizeof(request->output)) return fail(request, "The agent report is empty or exceeds the report buffer");
    strcpy_s(request->output, text.c_str());
    request->result = request->requestId[0] || text == "ready" ? 0 : 1;
    return request->result;
}

extern "C" __declspec(dllexport) DWORD WINAPI MyahNativeEntry(void* argument) {
    auto* request = static_cast<NativeRequest*>(argument);
    if (!request || request->version != 1) return 1;
    HMODULE jvm = GetModuleHandleW(L"jvm.dll");
    if (!jvm) return fail(request, "The target process has no loaded JVM");
    using GetVms = jint (JNICALL*)(JavaVM**, jsize, jsize*);
    auto getVms = reinterpret_cast<GetVms>(GetProcAddress(jvm, "JNI_GetCreatedJavaVMs"));
    if (!getVms) return fail(request, "The target JVM has no JNI invocation entry point");
    JavaVM* vm = nullptr;
    jsize count = 0;
    if (getVms(&vm, 1, &count) != JNI_OK || count != 1 || !vm) return fail(request, "No running Java VM was found");
    JNIEnv* env = nullptr;
    if (vm->AttachCurrentThreadAsDaemon(reinterpret_cast<void**>(&env), nullptr) != JNI_OK) {
        return fail(request, "Could not attach the native worker to the JVM");
    }
    DWORD result;
    if (env->PushLocalFrame(32) < 0) {
        javaFailed(env);
        result = fail(request, "Could not allocate a JNI local frame");
    } else {
        try { result = runAgent(request, vm, env, jvm); }
        catch (...) { result = fail(request, "Native agent request failed"); }
        javaFailed(env);
        env->PopLocalFrame(nullptr);
    }
    vm->DetachCurrentThread();
    return result;
}

