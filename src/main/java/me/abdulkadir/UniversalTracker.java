package me.abdulkadir;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class UniversalTracker extends JavaPlugin implements CommandExecutor {

    public HashMap<UUID, UUID> trackers = new HashMap<>();
    public HashMap<UUID, Location> lastPortalLocations = new HashMap<>();
    
    public static boolean GLOBAL_PARTICLES = true;
    public static boolean GLOBAL_AUTO_COMPASS = true;

    public static NamespacedKey TRACKER_KEY;
    private File dataFile;
    private FileConfiguration dataConfig;
    
    private File langFile;
    private FileConfiguration langConfig;

    private boolean isTaskRunning = false;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupLanguageSystem();
        loadSettings();

        TRACKER_KEY = new NamespacedKey(this, "ozel_pusula_id");
        loadData();
        registerCraftingRecipe();
        
        // Komutları kaydet
        getCommand("pusulaal").setExecutor(this);
        
        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        if (!trackers.isEmpty()) startCompassLoop();
        
        getLogger().info("Evrensel Pusula v3.0 (Final) Aktif!");
    }

    @Override
    public void onDisable() {
        saveData();
        trackers.clear();
        lastPortalLocations.clear();
    }

    public void loadSettings() {
        reloadConfig();
        GLOBAL_PARTICLES = getConfig().getBoolean("settings.default-particles", true);
        GLOBAL_AUTO_COMPASS = getConfig().getBoolean("settings.auto-compass", true);
    }
    
    private void setupLanguageSystem() {
        if (!new File(getDataFolder(), "lang/en.yml").exists()) saveResource("lang/en.yml", false);
        if (!new File(getDataFolder(), "lang/tr.yml").exists()) saveResource("lang/tr.yml", false);

        String langCode = getConfig().getString("language", "en");
        langFile = new File(getDataFolder(), "lang/" + langCode + ".yml");
        
        if (!langFile.exists()) {
            langFile = new File(getDataFolder(), "lang/en.yml");
        }
        langConfig = YamlConfiguration.loadConfiguration(langFile);
    }

    public void setLanguage(String code) {
        getConfig().set("language", code);
        saveConfig();
        setupLanguageSystem();
    }
    
    public String getCurrentLanguage() {
        return getConfig().getString("language", "en");
    }

    public String getLangMsg(String path) {
        if (langConfig == null) return "Error: Lang not loaded";
        return ChatColor.translateAlternateColorCodes('&', langConfig.getString("messages." + path, "&cMissing: " + path));
    }

    private void registerCraftingRecipe() {
        ItemStack resultCompass = getTrackerCompassItem();
        NamespacedKey recipeKey = new NamespacedKey(this, "tracker_craft");
        if (Bukkit.getRecipe(recipeKey) != null) return;
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, resultCompass);
        recipe.shape(" X ", "XRX", " X ");
        recipe.setIngredient('R', Material.REDSTONE);
        String matName = getConfig().getString("settings.crafting-material", "IRON_NUGGET");
        Material edgeMaterial;
        try { edgeMaterial = Material.valueOf(matName); } catch (IllegalArgumentException e) { edgeMaterial = Material.IRON_NUGGET; }
        recipe.setIngredient('X', edgeMaterial);
        Bukkit.addRecipe(recipe);
    }

    private void saveData() {
        dataFile = new File(getDataFolder(), "data.yml");
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        dataConfig.set("active-trackers", null);
        for (Map.Entry<UUID, UUID> entry : trackers.entrySet()) {
            dataConfig.set("active-trackers." + entry.getKey().toString(), entry.getValue().toString());
        }
        dataConfig.set("portal-locations", null);
        for (Map.Entry<UUID, Location> entry : lastPortalLocations.entrySet()) {
            dataConfig.set("portal-locations." + entry.getKey().toString(), entry.getValue());
        }
        try { dataConfig.save(dataFile); } catch (IOException e) { getLogger().severe("Veri kaydedilemedi!"); }
    }

    private void loadData() {
        dataFile = new File(getDataFolder(), "data.yml");
        if (!dataFile.exists()) return;
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        if (dataConfig.contains("active-trackers")) {
            for (String key : dataConfig.getConfigurationSection("active-trackers").getKeys(false)) {
                try { trackers.put(UUID.fromString(key), UUID.fromString(dataConfig.getString("active-trackers." + key))); } catch (Exception e) {}
            }
        }
        if (dataConfig.contains("portal-locations")) {
            for (String key : dataConfig.getConfigurationSection("portal-locations").getKeys(false)) {
                try {
                    Location loc = dataConfig.getLocation("portal-locations." + key);
                    if (loc != null) lastPortalLocations.put(UUID.fromString(key), loc);
                } catch (Exception e) {}
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) return false;
        
        if (command.getName().equalsIgnoreCase("pusulaal") || command.getName().equalsIgnoreCase("tracker")) {
            giveCompass((Player) sender);
            return true;
        }
        return false;
    }

    public void giveCompass(Player player) {
        player.getInventory().addItem(getTrackerCompassItem());
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1f);
        player.sendMessage(getLangMsg("compass-given"));
    }

    public ItemStack getTrackerCompassItem() {
        ItemStack compass = new ItemStack(Material.COMPASS);
        ItemMeta meta = compass.getItemMeta();
        if (meta != null) {
            // YENİ: İsim dilden çekiliyor
            String name = getLangMsg("item-name"); 
            meta.setDisplayName(name);
            
            // YENİ: Açıklama (Lore) dilden çekiliyor
            String lore = getLangMsg("item-lore");
            meta.setLore(Collections.singletonList(lore));
            
            meta.getPersistentDataContainer().set(TRACKER_KEY, PersistentDataType.BYTE, (byte) 1);
            compass.setItemMeta(meta);
        }
        return compass;
    }

    public boolean isTrackerCompass(ItemStack item) {
        if (item == null || item.getType() != Material.COMPASS) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(TRACKER_KEY, PersistentDataType.BYTE);
    }

    public void trackPlayer(Player hunter, Player target) {
        trackers.put(hunter.getUniqueId(), target.getUniqueId());
        if (target != null && hunter.getWorld().equals(target.getWorld())) {
             lastPortalLocations.put(target.getUniqueId(), target.getLocation());
        }
        if (!isTaskRunning) startCompassLoop();
        saveData();
    }

    public void stopTracking(Player hunter) {
        if (trackers.containsKey(hunter.getUniqueId())) {
            trackers.remove(hunter.getUniqueId());
            hunter.setCompassTarget(hunter.getWorld().getSpawnLocation());
            saveData();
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
                        if (GLOBAL_PARTICLES && isTrackerCompass(hunter.getInventory().getItemInMainHand())) {
                            showParticleTrail(hunter, targetLoc);
                        }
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