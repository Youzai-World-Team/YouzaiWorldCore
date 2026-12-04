package top.csituka.youzaiworldcore.event;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import top.csituka.youzaiworldcore.config.ChargedCreeperConfig;
import top.csituka.youzaiworldcore.config.EventSettings;
import top.csituka.youzaiworldcore.config.LaowuMemeConfig;
import top.csituka.youzaiworldcore.trialvault.TrialVaultConfig;

/** 可即时调整的全局事件开关，复用各模块的配置和持久化。 */
public enum ManagedEvent {
    @SuppressWarnings("null")
    NATURALLY_CHARGED_CREEPERS(ChargedCreeperConfig::isEnabled, ChargedCreeperConfig::setEnabled),
    @SuppressWarnings("null")
    TRIAL_VAULT(TrialVaultConfig::isEnabled, TrialVaultConfig::setEnabled),
    @SuppressWarnings("null")
    LAOWU(LaowuMemeConfig::isEnabled, LaowuMemeConfig::setEnabled),
    @SuppressWarnings("null")
    DEATH_SOUND(EventSettings::isDeathSoundEnabled, EventSettings::setDeathSound),
    @SuppressWarnings("null")
    JUKEBOX_LOOP(EventSettings::isJukeboxLoopEnabled, EventSettings::setJukeboxLoop),
    @SuppressWarnings("null")
    BABY_ZOMBIE_WEAK(EventSettings::isBabyZombieWeakEnabled, EventSettings::setBabyZombieWeak),
    @SuppressWarnings("null")
    WITHER_SKULL_DROP(EventSettings::isWitherSkullDropEnabled, EventSettings::setWitherSkullDrop),
    @SuppressWarnings("null")
    TRIDENT_VOID_PROTECT(EventSettings::isTridentVoidProtectEnabled, EventSettings::setTridentVoidProtect),
    @SuppressWarnings("null")
    CROP_XP_DROP(EventSettings::isCropXpDropEnabled, EventSettings::setCropXpDrop);

    private final String id;
    private final BooleanSupplier getter;
    private final Consumer<Boolean> setter;

    ManagedEvent(BooleanSupplier getter, Consumer<Boolean> setter) {
        this.id = name().toLowerCase(Locale.ROOT);
        this.getter = getter;
        this.setter = setter;
    }

    public String id() {
        return id;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public boolean isEnabled() {
        return getter.getAsBoolean();
    }

    public void setEnabled(boolean enabled) {
        setter.accept(enabled);
    }
}
