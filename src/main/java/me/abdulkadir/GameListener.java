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
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class GameListener implements Listener {

    private final UniversalTracker plugin;
    private final HashMap<UUID, Long> cooldowns = new HashMap<>();

    public GameListener(UniversalTracker plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onItemDrop(PlayerDropItemEvent event) {
        if (plugin.isTrackerCompass(event.getItemDrop().getItemStack()) && plugin.trackers.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getLangMsg("cannot-drop"));
            event.getPlayer().playSound(event.getPlayer().getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (UniversalTracker.GLOBAL_AUTO_COMPASS && plugin.trackers.containsKey(event.getEntity().getUniqueId())) {
            event.getDrops().removeIf(item -> plugin.isTrackerCompass(item));
        }
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (UniversalTracker.GLOBAL_AUTO_COMPASS && plugin.trackers.containsKey(player.getUniqueId())) {
            new BukkitRunnable() { @Override public void run() { plugin.giveCompass(player); } }.runTaskLater(plugin, 1L);
        }
    }

    @EventHandler public void onPlayerPortal(PlayerPortalEvent event) { plugin.lastPortalLocations.put(event.getPlayer().getUniqueId(), event.getFrom()); }
    @EventHandler public void onPlayerQuit(PlayerQuitEvent event) { }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (!plugin.isTrackerCompass(item)) return;

        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            if (isSpamming(player)) return;
            openTrackerGUI(player, 1);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1f);
        } else if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) {
            showTargetInfo(player);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        String title = event.getView().getTitle();
        if (title == null) return;
        
        String menuTitle = plugin.getLangMsg("gui.menu-title");
        // Başlığın renk kodlarını temizleyerek kontrol ediyoruz (Sorun olmasın diye)
        String settingsTitle = ChatColor.stripColor(plugin.getLangMsg("gui.settings"));

        if (title.startsWith(menuTitle)) {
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
                    player.sendMessage(plugin.getLangMsg("tracking-stopped"));
                    player.closeInventory();
                    break;
                case COMPARATOR:
                    if (!player.hasPermission("universaltracker.admin")) {
                        player.sendMessage(plugin.getLangMsg("no-permission"));
                        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                        return;
                    }
                    openSettingsGUI(player);
                    break;
                case SUNFLOWER:
                    openTrackerGUI(player, page);
                    player.sendMessage(plugin.getLangMsg("list-refreshed"));
                    break;
                case ARROW:
                    if (clicked.getItemMeta().getDisplayName().contains("»")) openTrackerGUI(player, page + 1);
                    else if (clicked.getItemMeta().getDisplayName().contains("«")) openTrackerGUI(player, page - 1);
                    break;
                case PLAYER_HEAD:
                    SkullMeta meta = (SkullMeta) clicked.getItemMeta();
                    if (meta != null && meta.getOwningPlayer() != null) {
                        Player target = meta.getOwningPlayer().getPlayer();
                        if (target != null) {
                            plugin.trackPlayer(player, target);
                            player.sendMessage(plugin.getLangMsg("target-set") + target.getName());
                            player.playSound(player.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1f);
                            player.closeInventory();
                        }
                    }
                    break;
            }
        }
        else if (ChatColor.stripColor(title).contains(settingsTitle)) { // AYARLAR MENÜSÜ
            event.setCancelled(true);
            if (event.getCurrentItem() == null) return;
            Player player = (Player) event.getWhoClicked();
            
            if (event.getCurrentItem().getType() == Material.ARROW) {
                openTrackerGUI(player, 1);
                return;
            }
            if (event.getSlot() == 2) {
                UniversalTracker.GLOBAL_PARTICLES = !UniversalTracker.GLOBAL_PARTICLES;
                openSettingsGUI(player); // Ekranı yenile
            } 
            else if (event.getSlot() == 4) { // DİL DEĞİŞTİRME BUTONU (Kitap)
                String current = plugin.getCurrentLanguage();
                String newLang = current.equals("en") ? "tr" : "en";
                
                plugin.setLanguage(newLang); // Dili değiştir ve kaydet
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                openSettingsGUI(player); // Menüyü yeni dille tekrar aç
            }
            else if (event.getSlot() == 6) {
                UniversalTracker.GLOBAL_AUTO_COMPASS = !UniversalTracker.GLOBAL_AUTO_COMPASS;
                openSettingsGUI(player); // Ekranı yenile
            }
        }
    }

    private void showTargetInfo(Player player) {
        UUID targetUUID = plugin.trackers.get(player.getUniqueId());
        if (targetUUID == null) {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(plugin.getLangMsg("actionbar-no-target")));
            return;
        }
        Player target = Bukkit.getPlayer(targetUUID);
        if (target != null && target.isOnline()) {
            String dimensionName = switch (target.getWorld().getEnvironment()) {
                case NORMAL -> "Overworld";
                case NETHER -> "Nether";
                case THE_END -> "The End";
                default -> "Unknown";
            };
            
            String msg = plugin.getLangMsg("actionbar-target-found")
                    .replace("%player%", target.getName())
                    .replace("%dimension%", dimensionName);

            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(msg));
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1f);
        } else {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(plugin.getLangMsg("actionbar-offline")));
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
        String menuTitle = plugin.getLangMsg("gui.menu-title");
        Inventory gui = Bukkit.createInventory(null, 54, menuTitle + " #" + page);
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
                meta.setLore(Collections.singletonList(plugin.getLangMsg("gui.track-lore")));
                head.setItemMeta(meta);
            }
            gui.addItem(head);
        }

        gui.setItem(45, createBtn(Material.BARRIER, plugin.getLangMsg("gui.stop-tracking")));
        gui.setItem(49, createBtn(Material.SUNFLOWER, plugin.getLangMsg("gui.refresh")));
        gui.setItem(53, createBtn(Material.COMPARATOR, plugin.getLangMsg("gui.settings")));

        if (page > 1) gui.setItem(48, createBtn(Material.ARROW, plugin.getLangMsg("gui.prev-page")));
        if (validTargets.size() > endIndex) gui.setItem(50, createBtn(Material.ARROW, plugin.getLangMsg("gui.next-page")));

        player.openInventory(gui);
    }

    private void openSettingsGUI(Player player) {
        // Başlığı dilden çekiyoruz
        Inventory gui = Bukkit.createInventory(null, 9, ChatColor.DARK_RED + ChatColor.stripColor(plugin.getLangMsg("gui.settings")));
        
        String pStatus = UniversalTracker.GLOBAL_PARTICLES ? plugin.getLangMsg("settings.particles-on") : plugin.getLangMsg("settings.particles-off");
        String aStatus = UniversalTracker.GLOBAL_AUTO_COMPASS ? plugin.getLangMsg("settings.autocompass-on") : plugin.getLangMsg("settings.autocompass-off");

        // 1. Partikül Butonu
        gui.setItem(2, createBtn(UniversalTracker.GLOBAL_PARTICLES ? Material.LIME_WOOL : Material.RED_WOOL, 
                plugin.getLangMsg("settings.particles-title") + pStatus));
        
        // 2. YENİ: DİL DEĞİŞTİRME BUTONU (ORTADA)
        gui.setItem(4, createBtn(Material.BOOK, plugin.getLangMsg("settings.language-title") + plugin.getLangMsg("settings.language-name")));
        
        // 3. Oto Pusula Butonu
        gui.setItem(6, createBtn(UniversalTracker.GLOBAL_AUTO_COMPASS ? Material.LIME_WOOL : Material.RED_WOOL, 
                plugin.getLangMsg("settings.autocompass-title") + aStatus));

        gui.setItem(8, createBtn(Material.ARROW, plugin.getLangMsg("gui.back")));
        player.openInventory(gui);
    }

    private ItemStack createBtn(Material mat, String name) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
        item.setItemMeta(meta);
        return item;
    }
}