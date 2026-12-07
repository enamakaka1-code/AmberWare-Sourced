package amberware.lb;

public abstract class Mode extends LbNode {
    protected final ModeGroup group;
    private final String name;

    protected Mode(ModeGroup group, String name) {
        super(group.module, group);
        this.group = group;
        this.name = name;
        group.register(this);
    }

    @Override
    protected boolean selected() {
        return group.isSelected(this);
    }

    public String getName() {
        return name;
    }
}
