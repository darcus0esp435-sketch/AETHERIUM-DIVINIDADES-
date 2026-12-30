# Actualización 0.4.0 — Base de identidad, protección y memoria persistente

## Qué incorpora
- **identity**: `DivineProfile` (categorías, dominio, 9 rasgos de 0 a 100, intereses, disgustos, temores, objetivos y riqueza en AC), validado e inmutable. `DivineIdentityRegistry` lee `identities.yml`; un perfil inválido se omite con aviso y no detiene el servidor.
- **protection**: `ProtectionGuard` con las reglas de Aevian. Deniega muerte definitiva, borrado de memoria o identidad y cambios a las reglas fundamentales. Convierte las acciones de entrega (dinero, objetos, beneficios, penalizaciones) en propuestas que el servidor debe validar. Toda derrota resulta en Caída Divina.
- **memory**: `DivineMemoryStore` sobre SQLite (sin servicios externos). Recuerdos con importancia, resúmenes locales de consolidación, respaldo y restauración. No existe ninguna operación de borrado.
- **Migración**: al iniciar, los recuerdos de `divinity-relationships.yml` pasan a la base de datos de forma idempotente. Cada recuerdo nuevo se guarda también en la base de datos, fuera del hilo principal.
- **admin**: nuevos subcomandos de `/aediv` (ver abajo).

## Compatibilidad
Se conservan sin cambios la Caída Divina, las relaciones, las conversaciones, los puentes de eventos y los archivos YAML. Si la memoria persistente falla o se desactiva (`memory.enabled: false`), el plugin sigue funcionando como en 0.3.3.

## Comandos nuevos (permiso `aetherium.divinidades.admin`)
- `/aediv identity list` · `/aediv identity show <id>`
- `/aediv memory <entidad> [cantidad]` · `/aediv memory-summary <entidad>` · `/aediv memory-status`
- `/aediv memory-backup`
- `/aediv memory-restore <archivo> CONFIRMAR` (guarda antes una copia del estado actual)

## Configuración (`config.yml`)
Sección `memory`: `enabled`, `database-file`, `backup-directory`, `consolidate-after-days`, `consolidation-interval-minutes`, `min-episodes-to-consolidate`, `keep-importance-at-least`.

## Lo que todavía NO está (siguientes etapas)
Emociones, cerebro de decisiones, motor de IA local, observación y avisos visuales, chat autónomo, pactos, patrocinio e integración con economía.

## Compilar
JDK 21: `gradle clean test build`. El workflow de GitHub Actions publica el JAR como artefacto.
