package com.aetherium.divinidades.core;

import com.aetherium.divinidades.DivinityConversationService;
import com.aetherium.divinidades.awareness.Observation;
import com.aetherium.divinidades.awareness.ObservationType;
import com.aetherium.divinidades.bonds.FavorService;
import com.aetherium.divinidades.bonds.OfferingEvaluator;
import com.aetherium.divinidades.bonds.Pact;
import com.aetherium.divinidades.bonds.PactService;
import com.aetherium.divinidades.bonds.PactTerms;
import com.aetherium.divinidades.identity.DivineIdentityRegistry;
import com.aetherium.divinidades.identity.DivineProfile;
import com.aetherium.divinidades.manifest.PlayerNotifications;
import com.aetherium.divinidades.social.ChatStore;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/** Comandos de los jugadores: pactos, favores, ofrendas, regalos pendientes, chat divino público y notificaciones. */
public final class PlayerCommands implements CommandExecutor {
    private interface Task { void run() throws Exception; }

    private final JavaPlugin plugin;
    private final DivineIdentityRegistry identities;
    private final DivineServices s;
    private final Random random;
    private final DivinityConversationService conversations;

    public PlayerCommands(JavaPlugin plugin, DivineIdentityRegistry identities, DivineServices services, Random random,
                          DivinityConversationService conversations) {
        this.plugin = plugin; this.identities = identities; this.s = services; this.random = random; this.conversations = conversations;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Este comando es solo para jugadores."); return true; }
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "divpact": pact(player, args); break;
            case "divfavor": favor(player, args); break;
            case "divoffer": offer(player, args); break;
            case "divclaim":
                s.sponsorship.claimAll(player.getUniqueId());
                player.sendMessage("§7Buscando regalos divinos pendientes...");
                break;
            case "divchat": chat(player, args); break;
            case "divnotify": notifyPrefs(player, args); break;
            case "divinvite": invite(player, args); break;
            case "divmsg": message(player, args); break;
            default: return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ pactos

    private void pact(Player player, String[] args) {
        String usage = "§eUso: /divpact list | info <id> | accept <id> | reject <id> | counter <id> <nuevas obligaciones>";
        if (args.length == 0) { player.sendMessage(usage); return; }
        UUID uuid = player.getUniqueId();
        String me = uuid.toString();
        async(player, () -> {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "list" -> {
                    int shown = 0;
                    for (Pact p : s.pacts.forRecipient(me, 20)) {
                        if (!p.isOpen()) continue;
                        player.sendMessage("§d" + shortId(p.id()) + " §7" + p.status() + " · " + nameOf(p.grantorId()) + ": " + p.conditions());
                        shown++;
                    }
                    if (shown == 0) player.sendMessage("§7No tienes pactos abiertos.");
                }
                case "info" -> {
                    Pact p = resolvePact(me, args, 1);
                    player.sendMessage("§d" + nameOf(p.grantorId()) + " §7(" + p.status() + ", revisión " + p.revision() + ")");
                    player.sendMessage("§7Condiciones: §f" + p.conditions());
                    player.sendMessage("§7Beneficios: §f" + p.benefits());
                    player.sendMessage("§7Obligaciones: §f" + p.obligations());
                    player.sendMessage("§7Si se incumple: §f" + p.breachConsequence());
                    player.sendMessage("§7Duración: §f" + (p.permanent() ? "permanente" : (p.durationMillis() / 86_400_000L) + " días"));
                }
                case "accept" -> {
                    Pact p = s.pacts.respond(resolvePact(me, args, 1).id(), me, true, System.currentTimeMillis());
                    player.sendMessage("§aHas sellado un pacto con §e" + nameOf(p.grantorId()) + "§a. Se recordará quién lo cumpla y quién lo traicione.");
                }
                case "reject" -> {
                    Pact p = s.pacts.respond(resolvePact(me, args, 1).id(), me, false, System.currentTimeMillis());
                    player.sendMessage("§7Has rechazado la propuesta de §e" + nameOf(p.grantorId()) + "§7. No tienes ninguna obligación.");
                }
                case "counter" -> {
                    if (args.length < 3) { player.sendMessage(usage); return; }
                    Pact base = resolvePact(me, args, 1);
                    String obligations = String.join(" ", List.of(args).subList(2, args.length));
                    long now = System.currentTimeMillis();
                    s.pacts.counter(base.id(), me, base.conditions(), base.benefits(), obligations, base.breachConsequence(), now);
                    Optional<DivineProfile> grantor = identities.get(base.grantorId());
                    boolean accepts = grantor.isPresent() && PactTerms.acceptsCounter(grantor.get(), random);
                    s.pacts.decideCounter(base.id(), accepts, now);
                    player.sendMessage(accepts ? "§a" + nameOf(base.grantorId()) + " acepta tus condiciones. El pacto está activo."
                            : "§7" + nameOf(base.grantorId()) + " rechaza tu contraoferta. El pacto no se ha formado.");
                }
                default -> player.sendMessage(usage);
            }
        });
    }

    private Pact resolvePact(String me, String[] args, int index) throws SQLException {
        if (args.length <= index) throw new IllegalArgumentException("Indica el identificador del pacto.");
        for (Pact p : s.pacts.forRecipient(me, 50)) if (p.id().startsWith(args[index])) return p;
        throw new IllegalArgumentException("No tienes ningún pacto con ese identificador.");
    }

    // ------------------------------------------------------------------ favores

    private void favor(Player player, String[] args) {
        String usage = "§eUso: /divfavor list | accept <id> | decline <id>";
        if (args.length == 0) { player.sendMessage(usage); return; }
        UUID uuid = player.getUniqueId();
        async(player, () -> {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "list" -> {
                    int shown = 0;
                    for (FavorService.Favor f : s.favors.forPlayer(uuid, 20)) {
                        if (f.status() != FavorService.Status.PENDING && f.status() != FavorService.Status.ACCEPTED) continue;
                        player.sendMessage("§d" + shortId(f.id()) + " §7" + f.status() + " · " + nameOf(f.entityId()) + ": " + f.description());
                        shown++;
                    }
                    if (shown == 0) player.sendMessage("§7No tienes favores pendientes.");
                }
                case "accept", "decline" -> {
                    if (args.length < 2) { player.sendMessage(usage); return; }
                    String id = null;
                    for (FavorService.Favor f : s.favors.forPlayer(uuid, 50)) if (f.id().startsWith(args[1])) id = f.id();
                    if (id == null) { player.sendMessage("§cNo tienes ningún favor con ese identificador."); return; }
                    long now = System.currentTimeMillis();
                    if (args[0].equalsIgnoreCase("accept")) {
                        s.favors.accept(id, uuid, now);
                        player.sendMessage("§aHas aceptado el favor. Cuando se cumpla, la divinidad lo recordará.");
                    } else {
                        s.favors.decline(id, uuid, now);
                        player.sendMessage("§7Has rechazado el favor. No ocurre nada más.");
                    }
                }
                default -> player.sendMessage(usage);
            }
        });
    }

    // ------------------------------------------------------------------ ofrendas

    private void offer(Player player, String[] args) {
        if (args.length < 1 || args.length > 2) { player.sendMessage("§eUso: /divoffer <divinidad> [cantidad] (con el objeto en la mano)"); return; }
        Optional<DivineProfile> profile = identities.get(args[0].toLowerCase(Locale.ROOT));
        if (profile.isEmpty()) { player.sendMessage("§cNo conozco a esa divinidad."); return; }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR) { player.sendMessage("§cSostén en la mano el objeto que quieres ofrendar."); return; }
        int amount = 1;
        if (args.length == 2) {
            try { amount = Integer.parseInt(args[1]); } catch (NumberFormatException ex) { player.sendMessage("§cCantidad inválida."); return; }
        }
        if (amount < 1 || amount > hand.getAmount()) { player.sendMessage("§cNo tienes esa cantidad en la mano."); return; }
        ItemStack given = hand.clone();
        given.setAmount(amount);
        if (hand.getAmount() == amount) player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        else hand.setAmount(hand.getAmount() - amount);
        final int offered = amount;
        final String key = given.getType().name();
        final DivineProfile target = profile.get();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                long now = System.currentTimeMillis();
                OfferingEvaluator.Result result = s.offerings.offer(target, player.getUniqueId(), player.getName(), key, offered, now);
                player.sendMessage("§d" + target.displayName() + " §7" + result.summary() + ".");
                s.awareness.observe(new Observation(player.getUniqueId(), player.getName(), ObservationType.OFFERING_MADE,
                        key + " x" + offered, Math.max(2, Math.min(6, 2 + offered / 8)), now));
            } catch (SQLException | RuntimeException ex) {
                plugin.getLogger().warning("Ofrenda fallida: " + ex.getMessage());
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    Map<Integer, ItemStack> left = player.getInventory().addItem(given);
                    for (ItemStack rest : left.values()) player.getWorld().dropItem(player.getLocation(), rest);
                    player.sendMessage("§cLa ofrenda no pudo registrarse; se te ha devuelto el objeto.");
                });
            }
        });
    }

    // ------------------------------------------------------------------ chat privado

    private void invite(Player player, String[] args) {
        String usage = "§eUso: /divinvite list | accept <id> | reject <id>";
        if (args.length == 0) { player.sendMessage(usage); return; }
        UUID uuid = player.getUniqueId();
        async(player, () -> {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "list" -> {
                    List<DivinityConversationService.Invitation> list = conversations.invitations(uuid);
                    if (list.isEmpty()) player.sendMessage("§7No tienes invitaciones de divinidades.");
                    for (DivinityConversationService.Invitation i : list)
                        player.sendMessage("§d" + shortId(i.id()) + " §7" + nameOf(i.entityId()) + " (" + i.entityId() + ") · " + i.state());
                }
                case "accept", "reject" -> {
                    if (args.length < 2) { player.sendMessage(usage); return; }
                    String id = null;
                    for (DivinityConversationService.Invitation i : conversations.invitations(uuid)) if (i.id().startsWith(args[1])) id = i.id();
                    if (id == null) { player.sendMessage("§cNo tienes ninguna invitación con ese identificador."); return; }
                    boolean accept = args[0].equalsIgnoreCase("accept");
                    DivinityConversationService.Invitation done = conversations.respondToInvitation(id, uuid, accept);
                    player.sendMessage(accept ? "§aConversación privada abierta. Escríbele con §e/divmsg " + done.entityId() + " <mensaje>"
                            : "§7Has rechazado la invitación. No ocurre nada más.");
                }
                default -> player.sendMessage(usage);
            }
        });
    }

    private void message(Player player, String[] args) {
        String usage = "§eUso: /divmsg <divinidad> <mensaje...> | /divmsg history <divinidad> [n]";
        if (args.length < 2) { player.sendMessage(usage); return; }
        if (args[0].equalsIgnoreCase("history")) {
            Optional<DivineProfile> p = identities.get(args[1].toLowerCase(Locale.ROOT));
            if (p.isEmpty()) { player.sendMessage("§cNo conozco a esa divinidad."); return; }
            int n = 10;
            if (args.length > 2) { try { n = Math.max(1, Math.min(30, Integer.parseInt(args[2]))); } catch (NumberFormatException ex) { player.sendMessage("§cCantidad inválida."); return; } }
            List<DivinityConversationService.Message> thread = conversations.privateMessages(p.get().id(), player.getUniqueId());
            if (thread.isEmpty()) { player.sendMessage("§7No tienes conversación privada con esa divinidad."); return; }
            for (DivinityConversationService.Message m : thread.subList(Math.max(0, thread.size() - n), thread.size()))
                player.sendMessage("§5[Privado] §d" + (m.senderType() == DivinityConversationService.SenderType.PLAYER ? "Tú" : m.senderName()) + "§7: §f" + m.body());
            return;
        }
        Optional<DivineProfile> profile = identities.get(args[0].toLowerCase(Locale.ROOT));
        if (profile.isEmpty()) { player.sendMessage("§cNo conozco a esa divinidad."); return; }
        s.privateChat.send(player, profile.get(), String.join(" ", List.of(args).subList(1, args.length)));
    }

    // ------------------------------------------------------------------ chat público y avisos

    private void chat(Player player, String[] args) {
        if (!player.hasPermission("aetherium.divinidades.chat.read")) { player.sendMessage("§cNo estás autorizado a leer el chat divino."); return; }
        int n = 10;
        if (args.length == 1) {
            try { n = Math.max(1, Math.min(30, Integer.parseInt(args[0]))); } catch (NumberFormatException ex) { player.sendMessage("§cCantidad inválida."); return; }
        }
        final int limit = n;
        async(player, () -> {
            List<ChatStore.Message> messages = s.chat.recentPublic(limit);
            if (messages.isEmpty()) { player.sendMessage("§7El chat divino está en silencio."); return; }
            for (ChatStore.Message m : messages) player.sendMessage("§5[" + m.channel() + "] §d" + nameOf(m.speakerId()) + "§7: §f" + m.text());
        });
    }

    private void notifyPrefs(Player player, String[] args) {
        String usage = "§eUso: /divnotify on | off | mute <constelaciones|divinidades|demoniacos|otros> | unmute <grupo>";
        if (args.length == 0) { player.sendMessage(usage); return; }
        UUID uuid = player.getUniqueId();
        async(player, () -> {
            long now = System.currentTimeMillis();
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "on" -> { s.notifications.setEnabled(uuid, true, now); player.sendMessage("§aManifestaciones divinas activadas."); }
                case "off" -> { s.notifications.setEnabled(uuid, false, now); player.sendMessage("§7Manifestaciones divinas desactivadas."); }
                case "mute", "unmute" -> {
                    PlayerNotifications.Group g = args.length > 1 ? parseGroup(args[1]) : null;
                    if (g == null) { player.sendMessage(usage); return; }
                    boolean mute = args[0].equalsIgnoreCase("mute");
                    s.notifications.setMuted(uuid, g, mute, now);
                    player.sendMessage(mute ? "§7Silenciado: " + g : "§aActivado: " + g);
                }
                default -> player.sendMessage(usage);
            }
        });
    }

    private static PlayerNotifications.Group parseGroup(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        if (t.startsWith("constel")) return PlayerNotifications.Group.CONSTELLATIONS;
        if (t.startsWith("divin") || t.startsWith("dios")) return PlayerNotifications.Group.DIVINITIES;
        if (t.startsWith("demon")) return PlayerNotifications.Group.DEMONIC;
        if (t.startsWith("otro")) return PlayerNotifications.Group.OTHER;
        return null;
    }

    // ------------------------------------------------------------------ utilidades

    private String nameOf(String id) { return identities.get(id).map(DivineProfile::displayName).orElse(id); }
    private static String shortId(String id) { return id.length() > 8 ? id.substring(0, 8) : id; }

    private void async(Player player, Task task) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try { task.run(); }
            catch (IllegalArgumentException | IllegalStateException ex) { player.sendMessage("§c" + ex.getMessage()); }
            catch (Exception ex) {
                plugin.getLogger().warning("Error en un comando de jugador: " + ex.getMessage());
                player.sendMessage("§cOcurrió un error. Inténtalo de nuevo más tarde.");
            }
        });
    }
}
