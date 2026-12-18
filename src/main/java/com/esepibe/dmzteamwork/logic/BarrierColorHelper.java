package com.esepibe.dmzteamwork.logic;

import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.dragonminez.common.stats.character.Character;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

public final class BarrierColorHelper {

    private BarrierColorHelper() {}

    public static int resolveBarrierColorRgb(Player carrier) {
        if (carrier == null) return 0x5CE6FF;
        try {
            StatsData data = StatsProvider.get(StatsCapability.INSTANCE, carrier).orElse(null);
            if (data != null && data.getCharacter() != null) {
                Character c = data.getCharacter();
                String race = c.getRace() != null ? c.getRace().toLowerCase(Locale.ROOT) : "";
                String activeForm = c.getActiveForm() != null ? c.getActiveForm().toLowerCase(Locale.ROOT) : "";
                String stackForm = c.getActiveStackForm() != null ? c.getActiveStackForm().toLowerCase(Locale.ROOT) : "";
                String combinedForm = (activeForm + " " + stackForm).trim();

                // Saiyan transformed-form barrier color (base Saiyan stays unchanged and uses its normal/aura color)
                if (race.contains("saiyan") && !combinedForm.isEmpty()) {
                    if (combinedForm.contains("ultra") || combinedForm.contains("instinct") || combinedForm.contains("mui") || combinedForm.contains("ui")) {
                        return 0xE8F4FF;
                    }
                    if (combinedForm.contains("beast")) {
                        return 0xFF5577;
                    }
                    if (combinedForm.contains("blue") || combinedForm.contains("ssb")) {
                        return 0x29B6F6;
                    }
                    if (combinedForm.contains("god") || combinedForm.contains("ssg")) {
                        return 0xFF4D6D;
                    }
                    if (combinedForm.contains("rose") || combinedForm.contains("black")) {
                        return 0xF48FB1;
                    }
                    if (combinedForm.contains("ssj3") || combinedForm.contains("super3") || combinedForm.contains("3")) {
                        return 0xFFCA28;
                    }
                    if (combinedForm.contains("ssj2") || combinedForm.contains("super2") || combinedForm.contains("2")) {
                        return 0xFFD54F;
                    }
                    if (combinedForm.contains("ssj") || combinedForm.contains("super") || combinedForm.contains("ikari") || combinedForm.contains("wrath")) {
                        return 0xFFD24C;
                    }
                }

                // Distinct race barrier colors for non-Saiyan DMZ races
                if (race.contains("bio")) return 0x3BF56A;
                if (race.contains("majin")) return 0xFF70C8;
                if (race.contains("glind")) return 0xB06BFF;
                if (race.contains("frost")) return 0xE6F4FF;
                if (race.contains("human")) return 0x42E8FF;
                if (race.contains("namek")) return 0x2EE68A;

                // Fallback to DMZ active aura color (also used by base Saiyan)
                try {
                    String activeHex = c.getActiveAuraColor();
                    if (activeHex != null && !activeHex.isBlank()) {
                        String clean = activeHex.startsWith("#") ? activeHex.substring(1) : activeHex;
                        return Integer.parseInt(clean, 16) & 0xFFFFFF;
                    }
                } catch (Throwable ignored) {
                }

                String auraHex = c.getAuraColor();
                if (auraHex != null && !auraHex.isBlank()) {
                    String clean = auraHex.startsWith("#") ? auraHex.substring(1) : auraHex;
                    return Integer.parseInt(clean, 16) & 0xFFFFFF;
                }
            }
        } catch (Throwable ignored) {
        }
        return 0x5CE6FF;
    }
}
