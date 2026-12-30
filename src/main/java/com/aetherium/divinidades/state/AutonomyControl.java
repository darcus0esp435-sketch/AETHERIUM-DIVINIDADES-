package com.aetherium.divinidades.state;

import java.sql.SQLException;

/** Banderas administrativas por divinidad: autonomía y suspensión temporal de su IA. */
public final class AutonomyControl {
    private final DivineStateStore state;

    public AutonomyControl(DivineStateStore state) { this.state = state; }

    public boolean isAutonomous(String entityId) throws SQLException { return state.getBoolean(entityId, "admin.autonomy", true); }
    public void setAutonomous(String entityId, boolean value, long now) throws SQLException { state.putBoolean(entityId, "admin.autonomy", value, now); }
    public boolean isAiSuspended(String entityId) throws SQLException { return state.getBoolean(entityId, "admin.ai-suspended", false); }
    public void setAiSuspended(String entityId, boolean value, long now) throws SQLException { state.putBoolean(entityId, "admin.ai-suspended", value, now); }
}
