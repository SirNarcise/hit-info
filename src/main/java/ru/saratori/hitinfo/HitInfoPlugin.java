package ru.saratori.hitinfo;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Показывает стрелявшему здоровье соперника после попадания не в ближнем бою. */
public class HitInfoPlugin extends JavaPlugin implements Listener {

    // Последний настоящий удар рукой: кто по кому и на каком тике
    private final Map<UUID, String> melee = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwing(PrePlayerAttackEntityEvent event) {
        melee.put(event.getPlayer().getUniqueId(),
                event.getAttacked().getUniqueId() + ":" + Bukkit.getCurrentTick());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        // Учитывает и стрелы, трезубцы, зелья, взрывы, и урон способностей
        if (!(event.getDamageSource().getCausingEntity() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof LivingEntity target) || target.equals(attacker)) return;
        if (!(target instanceof Player) && !getConfig().getBoolean("show-mobs", false)) return;

        DamageCause cause = event.getCause();
        if (cause == DamageCause.ENTITY_SWEEP_ATTACK || cause == DamageCause.THORNS) return;
        // Обычный удар: в этот же тик игрок сам кликнул по этой цели
        String swing = target.getUniqueId() + ":" + Bukkit.getCurrentTick();
        if (attacker.equals(event.getDamager()) && swing.equals(melee.get(attacker.getUniqueId()))) return;

        double damage = event.getFinalDamage();
        // На следующем тике здоровье уже уменьшено
        Bukkit.getScheduler().runTask(this, () -> report(attacker, target, damage));
    }

    private void report(Player attacker, LivingEntity target, double damage) {
        if (!attacker.isOnline()) return;
        Component name = Component.text(target.getName(), NamedTextColor.WHITE);
        if (target.isDead() || target.getHealth() <= 0) {
            attacker.sendMessage(name.append(Component.text(" убит", NamedTextColor.DARK_RED)));
            return;
        }
        AttributeInstance attribute = target.getAttribute(Attribute.MAX_HEALTH);
        double max = attribute == null ? 20 : attribute.getValue();
        double health = target.getHealth();
        double part = health / max;

        String state = part >= 0.85 ? "почти здоров" : part >= 0.6 ? "легко ранен"
                : part >= 0.35 ? "ранен" : part >= 0.15 ? "тяжело ранен" : "при смерти";
        NamedTextColor color = part >= 0.6 ? NamedTextColor.GREEN
                : part >= 0.35 ? NamedTextColor.YELLOW : NamedTextColor.RED;

        String text = ": " + state + ", ❤ " + hearts(health) + " из " + hearts(max);
        if (target.getAbsorptionAmount() > 0) text += " (+" + hearts(target.getAbsorptionAmount()) + " щита)";
        attacker.sendMessage(name.append(Component.text(text, color))
                .append(Component.text("  урон " + hearts(damage), NamedTextColor.GRAY)));
    }

    // Очки здоровья переводим в сердца с одним знаком после запятой
    private String hearts(double points) {
        double value = Math.ceil(points * 5) / 10.0;
        return value == Math.floor(value) ? String.valueOf((int) value) : String.valueOf(value);
    }
}
