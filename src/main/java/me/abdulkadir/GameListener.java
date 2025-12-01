package me.abdulkadir;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType; // Yeni
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class GameListener implements Listener {

    private final UniversalTracker plugin;
    private final HashMap<UUID, Long> cooldowns = new HashMap<>();

    public GameListener(UniversalTracker plugin) {
        this.plugin = plugin;
    }

    // --- YARDIMCI METOD: BU BİZİM PUSULA MI? ---
    private boolean isTrackerCompass(ItemStack item) {
        if (item == null || item.getType() != Material.COMPASS) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        
        // Mührü kontrol et
        return meta.getPersistentDataContainer().has(UniversalTracker.TRACKER_KEY, PersistentDataType.BYTE);
    }

    // --- OLAYLAR ---
    
    @EventHandler
    public void onItemDrop(PlayerDropItemEvent event) {
        // Sadece Bizim Pusulayı ve Takip Sırasında Atmayı Engelle
        if (isTrackerCompass(event.getItemDrop().getItemStack()) && plugin.trackers.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(ChatColor.RED + "Takip sırasında özel pusulayı yere atamazsın!");
            event.getPlayer().playSound(event.getPlayer().getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (UniversalTracker.GLOBAL_AUTO_COMPASS && plugin.trackers.containsKey(event.getEntity().getUniqueId())) {
            // Sadece bizim pusulaları koru
            event.getDrops().removeIf(this::isTrackerCompass);
        }
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (UniversalTracker.GLOBAL_AUTO_COMPASS && plugin.trackers.containsKey(player.getUniqueId())) {
            new BukkitRunnable() {
                @Override
                public void run() {
                    plugin.giveCompass(player);
                }
            }.runTaskLater(plugin, 1L);
        }
    }

    @EventHandler public void onPlayerPortal(PlayerPortalEvent event) { plugin.lastPortalLocations.put(event.getPlayer().getUniqueId(), event.getFrom()); }
    @EventHandler public void onPlayerQuit(PlayerQuitEvent event) { plugin.lastPortalLocations.put(event.getPlayer().getUniqueId(), event.getPlayer().getLocation()); }
    @EventHandler public void onWorldChange(PlayerChangedWorldEvent event) {}

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        // ARTIK SADECE "ÖZEL PUSULA" İSE ÇALIŞIR
        if (!isTrackerCompass(item)) return;

        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            if (isSpamming(player)) return;

            openTrackerGUI(player, 1);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1f);
        }
        else if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) {
            showTargetInfo(player);
        }
    }

    // --- MENÜ YÖNETİMİ (Kodun geri kalanı aynı) ---
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        String title = event.getView().getTitle();
        if (title == null) return;
        
        if (title.startsWith(ChatColor.DARK_BLUE + "Hedef Seçimi")) {
            event.setCancelled(true);
            if (event.getCurrentItem() == null) return;
            
            Player player = (Player) event.getWhoClicked();
            ItemStack clicked = event.getCurrentItem();
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);

            int page = 1;
            try { page = Integer.parseInt(title.split("#")[1]); } catch (Exception e) {}

            switch (clicked.getType()) {
                case BARRIER:
                    plugin.stopTracking(player);
                    player.sendMessage(ChatColor.RED + "Takip durduruldu.");
                    player.closeInventory();
                    break;
                case COMPARATOR:
                    openSettingsGUI(player);
                    break;
                case SUNFLOWER:
                    openTrackerGUI(player, page);
                    player.sendMessage(ChatColor.GREEN + "Liste yenilendi.");
                    break;
                case ARROW:
                    if (clicked.getItemMeta().getDisplayName().contains("Sonraki")) openTrackerGUI(player, page + 1);
                    else if (clicked.getItemMeta().getDisplayName().contains("Önceki")) openTrackerGUI(player, page - 1);
                    break;
                case PLAYER_HEAD:
                    SkullMeta meta = (SkullMeta) clicked.getItemMeta();
                    if (meta != null && meta.getOwningPlayer() != null) {
                        Player target = meta.getOwningPlayer().getPlayer();
                        if (target != null) {
                            plugin.trackPlayer(player, target);
                            player.sendMessage(ChatColor.GREEN + "Hedef: " + ChatColor.YELLOW + target.getName());
                            player.playSound(player.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1f);
                            player.closeInventory();
                        }
                    }
                    break;
            }
        }
        else if (title.equals(ChatColor.DARK_RED + "Yönetici Ayarları")) {
            event.setCancelled(true);
            if (event.getCurrentItem() == null) return;
            Player player = (Player) event.getWhoClicked();
            
            if (!player.isOp() && !player.hasPermission("universaltracker.admin")) {
                player.sendMessage(ChatColor.RED + "Yetkiniz yok!");
                return;
            }
            
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);

            if (event.getCurrentItem().getType() == Material.ARROW) {
                openTrackerGUI(player, 1);
                return;
            }
            
            if (event.getSlot() == 2) {
                UniversalTracker.GLOBAL_PARTICLES = !UniversalTracker.GLOBAL_PARTICLES;
                Bukkit.broadcastMessage(ChatColor.GOLD + "[Tracker] " + ChatColor.YELLOW + "Partiküller: " + (UniversalTracker.GLOBAL_PARTICLES ? "AÇIK" : "KAPALI"));
                openSettingsGUI(player);
            } else if (event.getSlot() == 6) {
                UniversalTracker.GLOBAL_AUTO_COMPASS = !UniversalTracker.GLOBAL_AUTO_COMPASS;
                Bukkit.broadcastMessage(ChatColor.GOLD + "[Tracker] " + ChatColor.YELLOW + "Oto-Pusula: " + (UniversalTracker.GLOBAL_AUTO_COMPASS ? "AÇIK" : "KAPALI"));
                openSettingsGUI(player);
            }
        }
    }

    private void showTargetInfo(Player player) {
        UUID targetUUID = plugin.trackers.get(player.getUniqueId());
        if (targetUUID == null) {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(ChatColor.GRAY + "Kimseyi takip etmiyorsun."));
            return;
        }
        
        Player target = Bukkit.getPlayer(targetUUID);
        if (target != null && target.isOnline()) {
            String boyut = switch (target.getWorld().getEnvironment()) {
                case NORMAL -> "Dünya";
                case NETHER -> ChatColor.RED + "Nether";
                case THE_END -> ChatColor.DARK_PURPLE + "End";
                default -> "?";
            };
            String msg = ChatColor.GOLD + "Hedef: " + ChatColor.YELLOW + target.getName() + ChatColor.GRAY + " | " + ChatColor.WHITE + boyut;
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(msg));
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1f);
        } else {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(ChatColor.RED + "Hedef Çevrimdışı!"));
        }
    }

    private boolean isSpamming(Player player) {
        if (cooldowns.containsKey(player.getUniqueId())) {
            if (System.currentTimeMillis() - cooldowns.get(player.getUniqueId()) < 1000) return true;
        }
        cooldowns.put(player.getUniqueId(), System.currentTimeMillis());
        return false;
    }

    private void openTrackerGUI(Player player, int page) {
        Inventory gui = Bukkit.createInventory(null, 54, ChatColor.DARK_BLUE + "Hedef Seçimi #" + page);
        List<Player> validTargets = new ArrayList<>();
        
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() != org.bukkit.GameMode.SPECTATOR && !p.getUniqueId().equals(player.getUniqueId())) {
                validTargets.add(p);
            }
        }

        int startIndex = (page - 1) * 45;
        int endIndex = Math.min(startIndex + 45, validTargets.size());

        for (int i = startIndex; i < endIndex; i++) {
            Player target = validTargets.get(i);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            if (meta != null) {
                meta.setOwningPlayer(target);
                meta.setDisplayName(ChatColor.YELLOW + target.getName());
                meta.setLore(Collections.singletonList(ChatColor.GREEN + "Takip Et"));
                head.setItemMeta(meta);
            }
            gui.addItem(head);
        }

        gui.setItem(45, createBtn(Material.BARRIER, ChatColor.RED + "Takibi Bırak"));
        gui.setItem(49, createBtn(Material.SUNFLOWER, ChatColor.AQUA + "Listeyi Yenile"));
        gui.setItem(53, createBtn(Material.COMPARATOR, ChatColor.GOLD + "Ayarlar"));

        if (page > 1) gui.setItem(48, createBtn(Material.ARROW, ChatColor.YELLOW + "« Önceki"));
        if (validTargets.size() > endIndex) gui.setItem(50, createBtn(Material.ARROW, ChatColor.YELLOW + "Sonraki »"));

        player.openInventory(gui);
    }

    private void openSettingsGUI(Player player) {
        Inventory gui = Bukkit.createInventory(null, 9, ChatColor.DARK_RED + "Yönetici Ayarları");
        
        gui.setItem(2, createBtn(UniversalTracker.GLOBAL_PARTICLES ? Material.LIME_WOOL : Material.RED_WOOL, 
                ChatColor.WHITE + "Partiküller: " + (UniversalTracker.GLOBAL_PARTICLES ? ChatColor.GREEN + "AÇIK" : ChatColor.RED + "KAPALI")));
        
        gui.setItem(6, createBtn(UniversalTracker.GLOBAL_AUTO_COMPASS ? Material.LIME_WOOL : Material.RED_WOOL, 
                ChatColor.WHITE + "Oto-Pusula: " + (UniversalTracker.GLOBAL_AUTO_COMPASS ? ChatColor.GREEN + "AÇIK" : ChatColor.RED + "KAPALI")));

        gui.setItem(8, createBtn(Material.ARROW, ChatColor.YELLOW + "« Geri Dön"));
        player.openInventory(gui);
    }

    private ItemStack createBtn(Material mat, String name) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        item.setItemMeta(meta);
        return item;
    }
}