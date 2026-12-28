package com.harold.groundzero.power;

/** What a plant block does. */
public enum Role {
    MILL(Processes.Kind.MILL),
    CONVERSION(Processes.Kind.CONVERSION),
    CENTRIFUGE(Processes.Kind.CENTRIFUGE),
    FABRICATOR(Processes.Kind.FABRICATOR),
    REPROCESSING(Processes.Kind.REPROCESSING),
    FUEL_CHANNEL(null),
    CONTROL_ROD(null),
    CONTROLLER(null),
    TURBINE(null);

    public final Processes.Kind kind;

    Role(Processes.Kind kind) {
        this.kind = kind;
    }

    public boolean machine() {
        return kind != null;
    }
}
