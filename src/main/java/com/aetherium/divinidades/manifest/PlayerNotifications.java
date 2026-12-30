package com.aetherium.divinidades.manifest;

import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.state.DivineStateStore;

import java.sql.SQLException;
import java.util.Locale;
import java.util.UUID;

/** Preferencias de notificación por jugador y por categoría de entidad. */
public final class PlayerNotifications {
    public enum Group {
        CONSTELLATIONS, DIVINITIES, DEMONIC, OTHER;

        public static Group of(DivineCategory c) {
            return switch (c) {
                case CONSTELLATION -> CONSTELLATIONS;
                case GOD, GODDESS, DEMIGOD, FORGOTTEN_GOD -> DIVINITIES;
                case DEMON_GOD, DEMON_GODDESS -> DEMONIC;
                default -> OTHER;
            };
        }

        public static Group parse(String s) {
            try { return valueOf(s.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException ex) { return null; }
        }
    }

    private final DivineStateStore state;
    public PlayerNotifications(DivineStateStore state) { this.state = state; }

    private static String id(UUID p) { return "player:" + p; }

    public boolean allows(UUID player, Group group) throws SQLException {
        if (!state.getBoolean(id(player), "notify.enabled", true)) return false;
        return !state.getBoolean(id(player), "notify.mute." + group.name(), false);
    }

    public void setEnabled(UUID player, boolean value, long now) throws SQLException { state.putBoolean(id(player), "notify.enabled", value, now); }
    public void setMuted(UUID player, Group group, boolean muted, long now) throws SQLException { state.putBoolean(id(player), "notify.mute." + group.name(), muted, now); }
}
