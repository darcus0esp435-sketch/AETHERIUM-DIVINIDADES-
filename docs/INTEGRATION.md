# Guía de integración con otros módulos de AETHERIUM

AETHERIUM-DIVINIDADES se comunica con los demás módulos mediante interfaces y eventos. Ningún módulo toca la base de datos de otro.

## 1. Economía (AETHERIUM-ECONOMY)
El patrocinio y las recompensas en AC se entregan **solo** a través de `EconomyGateway`. Tu módulo de economía debe registrarlo:

```java
getServer().getServicesManager().register(EconomyGateway.class, (player, amountAc, txId, reason) -> {
    // Usa txId como clave de idempotencia: si ya lo procesaste, devuelve DUPLICATE.
    if (ledger.alreadyProcessed(txId)) return EconomyGateway.Result.DUPLICATE;
    boolean ok = economy.deposit(player, amountAc, reason);
    if (ok) ledger.markProcessed(txId);
    return ok ? EconomyGateway.Result.OK : EconomyGateway.Result.REJECTED;
}, this, ServicePriority.Normal);
```
Sin gateway registrado, los premios en AC quedan en `PENDING_ECONOMY` y se entregan solos cuando aparezca (`/divclaim` o al entrar el jugador). Nunca se inventa saldo.

## 2. Objetos especiales y títulos
- `ItemDeliveryGateway`: si lo registras, tus objetos personalizados sustituyen la entrega de ítems de Minecraft (el catálogo de claves lo define DIVINIDADES; añade las tuyas en `ItemCatalog` si quieres reliquias propias).
- `CharactersGateway`: preparado para títulos y progresión.

## 3. Que las divinidades perciban tu módulo
Obtén el servicio `DivineAwareness` y avisa de lo que ocurra:

```java
DivineAwareness awareness = getServer().getServicesManager().load(DivineAwareness.class);
if (awareness != null) {
    getServer().getScheduler().runTaskAsynchronously(this, () -> awareness.observe(new Observation(
            player.getUniqueId(), player.getName(), ObservationType.RIFT_PARTICIPATION,
            "Grieta del Eco", /* importancia 1-10 */ 7, System.currentTimeMillis())));
}
```
Tipos disponibles: `BOSS_DEFEATED`, `REPEATED_DEFEAT`, `SURVIVED_DANGER`, `DISCOVERED_PLACE`, `EXTRAORDINARY_ITEM`, `FEAT`, `HELPED_OTHERS`, `PACT_BETRAYED`, `OFFERING_MADE`, `FACED_SUPERIOR`, `EXPLORED_WORLD`, `RIFT_PARTICIPATION`, `FUNNY_EVENT`. No envíes acciones comunes (romper bloques, matar mobs corrientes): cada divinidad decide qué le importa según su dominio y personalidad.

## 4. Pactos y favores
- `PactService.addListener(...)` recibe `ACTIVATED`, `COMPLETED`, `BROKEN`, `EXPIRED`, `REJECTED`, `CANCELLED`.
- Tu módulo puede confirmar el cumplimiento: `pactService.complete(id, now)` o `pactService.breach(id, nota, now)`.
- Los favores solo los confirma el servidor o un administrador: `FavorService.complete(id, now)`.

## 5. Favorabilidad
`FavorabilityService.score(profile, playerUuid, now)` devuelve -100..100 para condicionar diálogos, tiendas o accesos. `record(...)` añade hechos (`FavorKind`).

## 6. Presentación (AETHERIUM-VISUALS)
`ManifestationDisplay` centraliza los avisos (`showManifestation`, `showReward`). Los iconos son los glifos de `aetherium:divinities` (`Icon.glyph()`).

## 7. Reglas que ningún módulo debe saltarse
Aevian protege a todas las entidades: no hay muerte definitiva (solo Caída Divina). Las propuestas de dinero, objetos o beneficios pasan siempre por `ProtectionGuard`, el presupuesto de la divinidad y el libro de transacciones.
