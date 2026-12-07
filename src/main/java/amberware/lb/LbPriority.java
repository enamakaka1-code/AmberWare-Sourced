package amberware.lb;

public final class LbPriority {
    public static final int NOT_IMPORTANT = -20;
    public static final int NORMAL = 0;
    public static final int IMPORTANT_FOR_USAGE_1 = 20;
    public static final int IMPORTANT_FOR_USAGE_2 = 30;
    public static final int IMPORTANT_FOR_USAGE_3 = 35;
    public static final int IMPORTANT_FOR_PLAYER_LIFE = 40;
    public static final int IMPORTANT_FOR_USER_SAFETY = 60;

    private LbPriority() {
    }
}
