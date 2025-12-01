package me.abdulkadir;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey; // Yeni
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType; // Yeni
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.Collections;
import java.util.HashMap;
import java.util.UUID;

public class UniversalTracker extends JavaPlugin implements CommandExecutor {

    public HashMap<UUID, UUID> trackers = new HashMap<>();
    public HashMap<UUID, Location> lastPortalLocations = new HashMap<>();
    
    // AYARLAR
    public static boolean GLOBAL_PARTICLES = true;
    public static boolean GLOBAL_AUTO_COMPASS = true;

    // ÖZEL PUSULA KİMLİĞİ (MÜHÜR)
    public static NamespacedKey TRACKER_KEY;

    private boolean isTaskRunning = false;

    @Override
    public void onEnable() {
        // Mührü Tanımla
        TRACKER_KEY = new NamespacedKey(this, "ozel_pusula_id");

        getCommand("pusulaal").setExecutor(this);
        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        getLogger().info("Evrensel Pusula (v2.1 - Ozel Item) Aktif!");
    }

    @Override
    public void onDisable() {
        trackers.clear();
        lastPortalLocations.clear();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) return false;
        
        Player player = (Player) sender;
        if (command.getName().equalsIgnoreCase("pusulaal")) {
            giveCompass(player);
            return true;
        }
        return false;
    }

    public void giveCompass(Player player) {
        ItemStack compass = new ItemStack(Material.COMPASS);
        ItemMeta meta = compass.getItemMeta();
        
        if (meta != null) {
            meta.setDisplayName(ChatColor.GOLD + "Takip Pusulası");
            meta.setLore(Collections.singletonList(ChatColor.GRAY + "Menü için sağ tıkla"));
            
            // --- MÜHÜR BASMA İŞLEMİ ---
            // Pusulanın içine "1" değerinde gizli bir sayı koyuyoruz.
            meta.getPersistentDataContainer().set(TRACKER_KEY, PersistentDataType.BYTE, (byte) 1);
            
            compass.setItemMeta(meta);
        }
        
        player.getInventory().addItem(compass);
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1f);
        player.sendMessage(ChatColor.GREEN + "Özel Takip Pusulası verildi!");
    }

    public void trackPlayer(Player hunter, Player target) {
        trackers.put(hunter.getUniqueId(), target.getUniqueId());
        if (target != null) {
            lastPortalLocations.put(target.getUniqueId(), target.getLocation());
        }
        if (!isTaskRunning) startCompassLoop();
    }

    public void stopTracking(Player hunter) {
        if (trackers.containsKey(hunter.getUniqueId())) {
            trackers.remove(hunter.getUniqueId());
            hunter.setCompassTarget(hunter.getWorld().getSpawnLocation());
        }
    }

    private void startCompassLoop() {
        isTaskRunning = true;
        new BukkitRunnable() {
            @Override
            public void run() {
                if (trackers.isEmpty()) {
                    isTaskRunning = false;
                    this.cancel();
                    return;
                }

                for (UUID hunterUUID : trackers.keySet()) {
                    Player hunter = Bukkit.getPlayer(hunterUUID);
                    UUID targetUUID = trackers.get(hunterUUID);

                    if (hunter == null || !hunter.isOnline()) continue;

                    Player target = Bukkit.getPlayer(targetUUID);

                    if (target != null && target.isOnline()) {
                        Location targetLoc;
                        if (hunter.getWorld().equals(target.getWorld())) {
                            targetLoc = target.getLocation();
                        } else {
                            targetLoc = lastPortalLocations.get(targetUUID);
                            if (targetLoc == null || !targetLoc.getWorld().equals(hunter.getWorld())) continue;
                        }

                        hunter.setCompassTarget(targetLoc);
                        if (GLOBAL_PARTICLES) showParticleTrail(hunter, targetLoc);

                    } else {
                        hunter.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(ChatColor.RED + "⚠ HEDEF BAĞLANTISI KOPTU! ⚠"));
                    }
                }
            }
        }.runTaskTimer(this, 0L, 5L);
    }

    private void showParticleTrail(Player hunter, Location targetLoc) {
        Location start = hunter.getLocation().add(0, 1.3, 0); 
        Vector direction = targetLoc.toVector().subtract(start.toVector());
        double distance = Math.min(start.distance(targetLoc), 4.0);
        
        direction.normalize(); 

        for (double d = 1.0; d <= distance; d += 1.5) {
            Location pLoc = start.clone().add(direction.clone().multiply(d));
            hunter.spawnParticle(Particle.DUST, pLoc, 1, new Particle.DustOptions(org.bukkit.Color.RED, 1));
        }
    }
}