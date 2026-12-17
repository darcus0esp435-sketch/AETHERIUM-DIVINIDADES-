# Divinidades 0.3.3 — puentes de memoria de mundo

El plugin publica dos servicios Bukkit:
- `DivinityPlayerEventBridge`: memoria tipada de compras, viajes, contribuciones a Grietas y eventos diplomáticos.
- `DivinityWorldEventBridge`: API de acontecimientos de mundo para Economía, Portales, Grietas y Civilizations.

Los módulos externos pueden resolver el servicio mediante Bukkit ServicesManager y registrar un evento con la identidad de la entidad divina que debe recordarlo.

**Regla de personalidad:** registrar un recuerdo no cambia automáticamente cariño, confianza, rencor ni favor. La puntuación emocional permanece neutral; la IA de personalidad podrá interpretar el recuerdo en una fase posterior.

**Protección de Aevian:** este puente no altera la Caída Divina ni permite muerte definitiva. Solo registra acontecimientos y memoria persistente.
