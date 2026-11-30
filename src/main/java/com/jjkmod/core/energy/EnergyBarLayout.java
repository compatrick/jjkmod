package com.jjkmod.core.energy;

/**
 * Pure geometry for the cursed-energy bar, so the stacking rules are unit tested (spec section 13: "capacity grows
 * physically as earned, fill drains right to left, extra layers stack rather than overflow screen").
 *
 * <p>One full-width row represents {@link #LAYER_SIZE} energy. Below that the track itself is shorter, so a
 * Grade 4 beginner's bar is visibly smaller than a Special Grade's. Above that, layers stack.
 *
 * @param trackWidth      width of the capacity track (grows with capacity, capped at full width)
 * @param fillWidth       width of the top (partially filled) layer
 * @param completeLayers  number of completely full layers beneath the top layer
 * @param totalLayers     layers the full capacity occupies
 * @param low             at or below {@link #LOW_FRACTION} of max
 */
public record EnergyBarLayout(int trackWidth, int fillWidth, int completeLayers, int totalLayers, boolean low) {
    public static final double LAYER_SIZE = 2500;
    public static final double LOW_FRACTION = 0.2;

    public static EnergyBarLayout compute(double energy, double max, int fullWidth) {
        if (max <= 0) return new EnergyBarLayout(0, 0, 0, 0, false);
        energy = Math.max(0, Math.min(max, energy));
        int totalLayers = (int) Math.ceil(max / LAYER_SIZE);
        int track = (int) Math.round(fullWidth * Math.min(1.0, max / LAYER_SIZE));
        track = Math.max(track, 8);

        int complete = (int) Math.floor(energy / LAYER_SIZE);
        double remainder = energy - complete * LAYER_SIZE;
        if (complete > 0 && remainder < 1e-9) {
            // Exactly on a boundary: show the layer below as completely full rather than an empty new layer.
            complete--;
            remainder = LAYER_SIZE;
        }
        complete = Math.min(complete, totalLayers - 1);
        // Each layer spans LAYER_SIZE, except the last, which spans whatever capacity remains, so a full reserve
        // always looks full.
        double layerSpan = complete == totalLayers - 1 ? max - complete * LAYER_SIZE : LAYER_SIZE;
        int fill = (int) Math.round(track * Math.min(1.0, remainder / layerSpan));
        boolean low = energy <= max * LOW_FRACTION;
        return new EnergyBarLayout(track, fill, complete, totalLayers, low);
    }
}
