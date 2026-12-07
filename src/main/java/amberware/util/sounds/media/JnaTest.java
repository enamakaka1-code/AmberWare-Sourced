package amberware.util.sounds.media;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.ptr.IntByReference;

public class JnaTest {
    public static void test() {
        System.out.println(User32.INSTANCE);
    }
}
