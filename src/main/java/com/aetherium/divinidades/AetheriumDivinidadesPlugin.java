package com.aetherium.divinidades;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.ServicePriority;

public final class AetheriumDivinidadesPlugin extends JavaPlugin {
    private DivinityRecoveryService recoveryService;
    private DivinityConversationService conversations;
    private DivinityRelationshipService relationships;
    private DivinityPlayerEventBridge eventBridge;
    private DivinityWorldEventBridge worldEventBridge;
    @Override public void onEnable(){
        saveDefaultConfig();recoveryService=new DivinityRecoveryService(this);recoveryService.load();
        relationships=new DivinityRelationshipService(this);relationships.load();
        conversations=new DivinityConversationService(this,relationships);conversations.load();
        eventBridge=new DivinityPlayerEventBridge(relationships);
        worldEventBridge=new DivinityWorldEventBridge(eventBridge);
        getServer().getServicesManager().register(DivinityPlayerEventBridge.class,eventBridge,this,ServicePriority.Normal);
        getServer().getServicesManager().register(DivinityWorldEventBridge.class,worldEventBridge,this,ServicePriority.Normal);
        getCommand("aediv").setExecutor(this::onDivinityCommand);
        getLogger().info("AETHERIUM-DIVINIDADES 0.3.3 habilitado. La protección de Aevian está activa.");
    }
    @Override public void onDisable(){if(worldEventBridge!=null)getServer().getServicesManager().unregister(DivinityWorldEventBridge.class,worldEventBridge);
        if(eventBridge!=null)getServer().getServicesManager().unregister(DivinityPlayerEventBridge.class,eventBridge);if(recoveryService!=null)recoveryService.save();if(relationships!=null)relationships.save();}
    public DivinityRecoveryService recovery(){return recoveryService;}
    public DivinityConversationService conversations(){return conversations;}
    public DivinityRelationshipService relationships(){return relationships;}
    public DivinityPlayerEventBridge eventBridge(){return eventBridge;}
    public DivinityWorldEventBridge worldEventBridge(){return worldEventBridge;}

    private boolean onDivinityCommand(CommandSender sender,Command command,String label,String[] args){
        if(!sender.hasPermission("aetherium.divinidades.admin")){sender.sendMessage("§cNo tienes permiso.");return true;}
        if(args.length==2&&args[0].equalsIgnoreCase("fall")){try{var r=recoveryService.beginFall(args[1]);sender.sendMessage("§dCaída Divina registrada para §e"+r.id()+"§d. Su esencia permanece protegida; no existe muerte definitiva.");sender.sendMessage("§7Recuperación prevista: "+new java.util.Date(r.completesAt()));}catch(RuntimeException ex){sender.sendMessage("§c"+ex.getMessage());}return true;}
        if(args.length==3&&args[0].equalsIgnoreCase("relation")){try{var relation=relationships.get(args[1],java.util.UUID.fromString(args[2]));sender.sendMessage("§dRelación §7con §e"+args[1]+"§7: "+relation.values());sender.sendMessage("§7Recuerdos registrados: §f"+relation.memories().size());}catch(IllegalArgumentException ex){sender.sendMessage("§cUUID inválido.");}return true;}
        if(args.length==2&&args[0].equalsIgnoreCase("status")){var found=recoveryService.get(args[1]);if(found.isEmpty())sender.sendMessage("§7No hay estado de recuperación registrado para esa entidad.");else{var r=found.get();long remaining=Math.max(0,(r.completesAt()-System.currentTimeMillis())/1000L);sender.sendMessage("§d"+r.id()+" §7Estado: "+r.status()+" · Tiempo restante: "+remaining+"s");}return true;}
        sender.sendMessage("§eUso: /aediv fall <id> | /aediv status <id> | /aediv relation <entidad> <uuid>");return true;
    }
}
