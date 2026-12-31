package com.aetherium.divinidades.notice;

import com.aetherium.divinidades.identity.DivineCategory;
import com.aetherium.divinidades.support.Profiles;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FavorNoticeTest {
    @Test void favorNoticeUsesDivinityVoiceAndExplainsDeadline() {
        var proud = Profiles.make("orgullosa", DivineCategory.GODDESS, "guerra", List.of(), Map.of(), 0);
        String message = NoticeText.favor(proud, "Derrota a una criatura poderosa.", 7);
        assertTrue(message.contains("Derrota a una criatura poderosa."));
        assertTrue(message.contains("7 días."));
        assertTrue(message.contains("digno de tu valor"));
        assertEquals(Notice.Kind.FAVOR, Notice.Kind.valueOf("FAVOR"));
    }
}
