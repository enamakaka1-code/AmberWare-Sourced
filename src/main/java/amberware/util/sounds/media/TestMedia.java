package amberware.util.sounds.media;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.HMODULE;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.W32APIOptions;
import com.sun.jna.Library;

public class TestMedia {
    public interface CustomPsapi extends Library {
        CustomPsapi INSTANCE = Native.load("psapi", CustomPsapi.class, W32APIOptions.DEFAULT_OPTIONS);
        int GetModuleBaseNameW(WinNT.HANDLE hProcess, HMODULE hModule, char[] lpBaseName, int nSize);
    }

    public static void main(String[] args) {
        User32.INSTANCE.EnumWindows((hWnd, arg) -> {
            IntByReference pid = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(hWnd, pid);
            WinNT.HANDLE hProcess = Kernel32.INSTANCE.OpenProcess(0x0400 | 0x0010, false, pid.getValue());
            if (hProcess != null) {
                char[] exeName = new char[512];
                CustomPsapi.INSTANCE.GetModuleBaseNameW(hProcess, null, exeName, 512);
                String processName = Native.toString(exeName);
                Kernel32.INSTANCE.CloseHandle(hProcess);

                System.out.println("Process: " + processName);
            }
            return true;
        }, null);
    }
}
