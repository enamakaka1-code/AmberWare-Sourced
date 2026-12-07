package amberware.util.render.fx;

@FunctionalInterface
public interface FxEasing {
    double ease(double t);

    FxEasing LINEAR = t -> t;
    FxEasing QUAD_IN = t -> t * t;
    FxEasing QUAD_OUT = t -> 1.0 - (1.0 - t) * (1.0 - t);
    FxEasing QUAD_IN_OUT = t -> t < 0.5 ? 2.0 * t * t : 1.0 - Math.pow(-2.0 * t + 2.0, 2.0) / 2.0;
    FxEasing CUBIC_IN = t -> t * t * t;
    FxEasing CUBIC_OUT = t -> 1.0 - Math.pow(1.0 - t, 3.0);
    FxEasing CUBIC_IN_OUT = t -> t < 0.5 ? 4.0 * t * t * t : 1.0 - Math.pow(-2.0 * t + 2.0, 3.0) / 2.0;
    FxEasing QUART_OUT = t -> 1.0 - Math.pow(1.0 - t, 4.0);
    FxEasing QUINT_OUT = t -> 1.0 - Math.pow(1.0 - t, 5.0);
    FxEasing SINE_IN = t -> 1.0 - Math.cos(t * Math.PI / 2.0);
    FxEasing SINE_OUT = t -> Math.sin(t * Math.PI / 2.0);
    FxEasing SINE_IN_OUT = t -> -(Math.cos(Math.PI * t) - 1.0) / 2.0;
    FxEasing CIRC_OUT = t -> Math.sqrt(1.0 - Math.pow(t - 1.0, 2.0));
    FxEasing EXPO_OUT = t -> t >= 1.0 ? 1.0 : 1.0 - Math.pow(2.0, -10.0 * t);
    FxEasing BACK_OUT = t -> 1.0 + 2.70158 * Math.pow(t - 1.0, 3.0) + 1.70158 * Math.pow(t - 1.0, 2.0);
    FxEasing ELASTIC_OUT = t -> t == 0.0 || t == 1.0 ? t
            : Math.pow(2.0, -10.0 * t) * Math.sin((t * 10.0 - 0.75) * (Math.PI * 2.0 / 3.0)) + 1.0;
    FxEasing BOUNCE_OUT = t -> {
        double n = 7.5625, d = 2.75;
        if (t < 1.0 / d) return n * t * t;
        if (t < 2.0 / d) return n * Math.pow(t - 1.5 / d, 2.0) + 0.75;
        if (t < 2.5 / d) return n * Math.pow(t - 2.25 / d, 2.0) + 0.9375;
        return n * Math.pow(t - 2.625 / d, 2.0) + 0.984375;
    };
}
