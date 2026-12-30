# Actualización 0.5.0 — Divinidades autónomas

Incorpora las etapas 2 a 8 sobre la base de 0.4.0 (identidad, protección de Aevian y memoria SQLite). No se eliminó ningún sistema anterior: la Caída Divina, las relaciones, las conversaciones, los puentes de eventos y los YAML siguen funcionando igual.

## Arquitectura (módulos independientes)
| Paquete | Qué hace |
|---|---|
| `identity` | Perfiles: categoría, dominio, 9 rasgos 0-100, intereses, disgustos, temores, objetivos, riqueza |
| `memory` | SQLite: recuerdos, resúmenes de consolidación, respaldo/restauración, acceso SQL compartido. No existe operación de borrado |
| `state` | Estado clave-valor por entidad y banderas administrativas (autonomía, IA suspendida) |
| `emotions` | 9 emociones con intensidad y decaimiento; reacción distinta según personalidad |
| `relationships` | Grafo dirigido entre divinidades (amistad, confianza, rivalidad, celos...) |
| `brain` | Decisión por utilidad (personalidad + ánimo + contexto); el silencio es una opción válida; objetivos persistentes |
| `ai` | Motor local asíncrono: cola con prioridad, concurrencia limitada, caché, reconexión con espera creciente, Ollama y llama.cpp, filtro de salida, prompts y frases locales de respaldo |
| `awareness` | Observa acontecimientos reales, decide quién les presta atención (dominio + rasgos), 7 niveles de interés por jugador |
| `manifest` | Mensajes de observación (anónima/parcial/identificada/directa), título con icono de 5 s, anti-spam, preferencias por jugador |
| `social` | Chat divino autónomo: universal, privado, grupo, reunión, temático. Persiste y se retoma tras reinicios |
| `bonds` | Pactos (propuesta, negociación, renovación, cumplimiento, traición, expiración), favores, ofrendas, favorabilidad contextual |
| `sponsorship` | Patrocinio sin pacto: presupuesto propio, planificación por personalidad, libro de transacciones, entrega segura, recurrente |
| `integration` | Interfaces `EconomyGateway`, `ItemDeliveryGateway`, `CharactersGateway` (se registran en el ServicesManager) |
| `protection` | Reglas inmutables de Aevian |
| `admin` / `core` | Comandos de administración y de jugadores |

## Cómo se conectan las piezas (causa → efecto reales)
1. Un acontecimiento real del servidor (`WorldEventListener` u otro módulo llamando a `DivineAwareness.observe`) llega a las divinidades que lo atienden según su dominio y rasgos.
2. Su interés por el jugador sube, su ánimo cambia y la observación queda en su memoria.
3. Eso puede producir una **manifestación** («Una constelación te observa con interés»), un **patrocinio** o una **propuesta de pacto**.
4. Las divinidades **conversan** sobre hechos reales aún no comentados. Al terminar, la conversación refuerza su interés por el jugador y puede provocar nuevas manifestaciones: el chat causa decisiones, no es texto decorativo.
5. Todo se recuerda: memoria, relaciones, favorabilidad, historial de pactos y transacciones.

## Ventanas de las divinidades: ficha y avisos
Las dos ventanas comparten estilo: **un cuadro para el retrato de la divinidad y un cuadro donde se escribe su texto**.

**Ficha (`/divinidad`)** — para cuando el jugador ya tiene relación con la divinidad (pacto o patrocinio). `/divinidad` lista las entidades que conoce y `/divinidad <id>` abre la ficha. Una entidad se conoce cuando se ha dado a conocer, tiene un pacto con el jugador o le hizo un patrocinio no anónimo. El cuadro de texto muestra nombre, categoría, dominio, estado de patrocinio, sello, enfriamiento y un extracto de su historia. Botones, todos operativos:
- **Contrato**: muestra los términos del pacto. **Aceptar / Rechazar**: responden a la propuesta pendiente. **Renovar**: lo decide la divinidad según su carácter y la favorabilidad (si acepta, propone la renovación y el jugador pulsa Aceptar). **Cancelar**: termina el pacto tras confirmar (la divinidad lo recuerda).
- **Recibir sello**: entrega un objeto «Sello de X». **Estigma**: activa la bendición propia de la divinidad durante `card.stigma-seconds`. Ambos exigen patrocinio, tienen enfriamiento (`card.seal-cooldown-days`, `card.stigma-cooldown-hours`) y se entregan por el libro de transacciones (una sola vez).
- **Cerrar**. Los botones no disponibles salen oscurecidos y explican el motivo al pasar el cursor.
- La ficha ya no dibuja cuadros en la parte inferior: queda un panel liso. Minecraft siempre muestra las casillas del inventario del jugador debajo de cualquier ventana, y no se pueden ocultar sin un mod; los clics en ellas están bloqueados mientras la ventana está abierta.

**Avisos (`/divaviso`)** — ventana con retrato, cuadro de diálogo y los botones **Aceptar** y **Rechazar**. Se abre sola cuando llega un aviso y el jugador no tiene otra ventana abierta (`notices.auto-open`); si no, se avisa por chat. Los avisos persisten (el jugador los encuentra al volver) y caducan sin consecuencias a las `notices.expire-hours` horas. Hay dos tipos:
- **Regalo**: cuando una divinidad decide patrocinar a un jugador, el regalo (AC, objeto o bendición) se le **ofrece** y solo se entrega si lo acepta (`sponsorship.require-acceptance`; con `false` vuelve a la entrega directa). Rechazarlo o dejarlo caducar devuelve su coste al presupuesto de la divinidad y no cuenta para los límites; una divinidad muy orgullosa se toma mal un rechazo, las demás no.
- **Propuesta de servicio**: cuando una divinidad se interesa mucho por un jugador y le propone un pacto («¿quieres servirme?»). Aceptar sella el pacto; rechazar no tiene consecuencias.

**Texto dentro de los cuadros.** El texto se dibuja en el título del inventario con una fuente de ancho fijo del resource pack (5 px por carácter, 20 caracteres por línea y 7 líneas en el cuadro), colocado con desplazamientos exactos. Cada divinidad habla con su estilo. El mensaje completo también llega por chat y como texto emergente. Es una técnica estándar, pero **no la he podido ver dentro del juego**: si el texto o el retrato salen desplazados, se ajusta con `FIRST_TOP`, `PANEL_X` y `ascent` (ver `tools/make_card_assets.py` y `DialogFont.java`).

**Resource pack:** ejecuta `python3 tools/make_card_assets.py` (necesita Pillow) para generar los fondos, los retratos de `tools/portraits_src/`, la fuente del diálogo y los objetos invisibles. Los datos de la ficha van en `identities.yml` bajo `card: {epithet, lore, portrait}`. Usa objetos con modelo propio (Minecraft 1.21.4): sin el pack, los jugadores verían papeles. Una pantalla de cliente propia puede dibujar los mismos datos (`CardView`, `Notice`) con tu estilo.

## Contacto directo y chat privado
Cuando una divinidad llega al nivel de revelación **directa** («X ha decidido presentarse ante ti»), crea una invitación (`requestPrivateInvitation`). El jugador la ve con `/divinvite list` y decide con `accept` o `reject`. Solo tras aceptar existe el hilo privado: `/divmsg <divinidad> <mensaje>`. La divinidad responde de forma asíncrona con su ánimo, lo que siente por el jugador (favorabilidad) y lo que recuerda de él; sin IA usa su alternativa local. Si está en Caída Divina, no responde. Observar el chat público no da acceso a mensajes privados, y los comandos de administración no muestran su contenido. Con `social.broadcast-to-authorized: true`, los jugadores con el permiso `aetherium.divinidades.chat.read` ven además el chat público en vivo.

## Mantenimiento automático
Cada día: respaldo de la base de datos (`backups/auto-AAAAMMDD-HHMMSS.db`, se conservan los últimos `memory.auto-backup-keep`; solo rota sus propios archivos) y limpieza de transcripciones de conversaciones cerradas con más de `social.keep-chat-days` días y de observaciones ya comentadas con más del doble. La memoria de las divinidades (recuerdos, relaciones, pactos, transacciones) nunca se elimina: de cada conversación queda su resumen como recuerdo.

## Reglas de seguridad
- La IA solo **propone**. Cada recompensa pasa por `ProtectionGuard`, el presupuesto de la divinidad, los límites configurables y el libro de transacciones.
- El dinero se entrega solo mediante `EconomyGateway` con el identificador de transacción como clave de idempotencia. Sin economía registrada, la recompensa queda pendiente (`PENDING_ECONOMY`), nunca se inventa saldo.
- Los objetos salen de un catálogo cerrado, solo se entregan completos (sin entregas parciales) y una transacción solo puede reclamarse una vez. Inventario lleno → pendiente (`/divclaim`). Tras un reinicio, las entregas de objetos interrumpidas pasan a `REVIEW` para no duplicar.
- Comentar un hecho en el chat divino nunca genera dinero (marca `[chat]`).
- Las bendiciones son efectos temporales y beneficiosos (máx. 10 min). No hay maldiciones destructivas: un pacto roto retira el favor y lo registra en la memoria.
- El patrocinio no crea pactos, deudas ni obligaciones. Los pactos requieren propuesta y aceptación expresas.
- Las conversaciones privadas nunca se devuelven por `/divchat`.

## Comandos
Jugadores: `/divpact list|info|accept|reject|counter`, `/divfavor list|accept|decline`, `/divoffer <divinidad> [n]`, `/divclaim`, `/divchat [n]` (permiso `aetherium.divinidades.chat.read`), `/divnotify on|off|mute|unmute`, `/divinvite list|accept|reject` y `/divmsg <divinidad> <mensaje>` / `/divmsg history <divinidad> [n]` (chat privado).

Administración (`aetherium.divinidades.admin`): `/aediv mind|goals|relations|events <id>`, `autonomy <id> on|off`, `task-reset <id>`, `ai status|errors|limits|suspend|resume|model|reload`, `perf`, `chat-status`, `pact list|info|complete|breach|cancel|expire`, `favor-done`, `favorability`, `sponsor status|recent|recover|claim`, `manifest-test <ICONO|reward>`, además de `identity list|show|reload` y `memory*` de la 0.4.0. Para empezar rápido, copia arquetipos de `docs/identities-example.yml` a `identities.yml` y usa `/aediv identity reload`. La guía para otros módulos está en `docs/INTEGRATION.md`. Ningún comando borra identidad ni memoria permanente.

## Motor de IA local
1. Instala Ollama (o llama.cpp en modo servidor) en tu propio equipo y descarga un modelo abierto cuantizado (por ejemplo `ollama pull llama3.2:3b`).
2. Ajusta `ai.provider`, `ai.url` y `ai.model` en `config.yml` y usa `/aediv ai reload`. Cambiar de modelo no borra memoria ni identidad.
3. Si el motor no responde, tras `ai.failures-before-offline` fallos se marca como caído, las divinidades usan frases y decisiones locales y se reintenta automáticamente con espera creciente. `ai.enabled: false` lo desactiva por completo. El servidor arranca igual.

## Resource pack (iconos y fuente)
Carpeta `resourcepack/`: 18 iconos en `assets/aetherium/textures/gui/divinities/{behavior,relationships,rewards}/` y la fuente `assets/aetherium/font/divinities.json` (glifos U+E000 a U+E011). Los 12 iconos de comportamiento y relaciones salen de tu hoja; **los 6 de `rewards` son provisionales** y puedes sustituirlos manteniendo los nombres. El workflow publica el pack como artefacto. Súbelo a los jugadores como resource pack del servidor.

**Posición de los avisos:** se muestran como título (icono arriba, texto debajo) durante `fade-in + stay + fade-out` ticks (5 s por defecto), configurables en `manifest.title.*`. La altura exacta depende de la resolución y del GUI scale del cliente. Para subir o bajar el icono, edita `ascent` y `height` en `divinities.json` y prueba con `/aediv manifest-test OBSERVATION`. La colocación al píxel sobre el nombre de un NPC requeriría un mod de cliente.

## Integración con otros módulos
- **ECONOMY / ITEMS / CHARACTERS:** implementa y registra `EconomyGateway`, `ItemDeliveryGateway` o `CharactersGateway` en el `ServicesManager`.
- **GRIETAS, WORLDS, PORTALES, CIVILIZACIONES:** llama a `DivineAwareness.observe(new Observation(...))` (servicio registrado) con el tipo adecuado (`RIFT_PARTICIPATION`, `DISCOVERED_PLACE`, `EXPLORED_WORLD`, `HELPED_OTHERS`...). Los eventos de pactos se pueden consumir con `PactService.addListener`.
- **VISUALS:** `ManifestationDisplay` centraliza la presentación; puede sustituirse por una implementación propia.

## Publicar una versión descargable
Crea una etiqueta, por ejemplo `git tag v0.5.0 && git push origin v0.5.0`. El workflow compila, ejecuta los tests y publica una Release de GitHub con el JAR de Paper y el resource pack. En los demás pushes, ambos quedan como artefactos de la ejecución.

## Tests
Unas 100 pruebas en total (nuevas y anteriores): motor de IA (caché, caída, reconexión), filtro de salida, emociones, decisión, interés, afinidad, manifestaciones, favorabilidad, ciclo completo de pactos, favores, ofrendas, planificador de recompensas, presupuesto atómico, libro de transacciones (sin doble entrega), vida social completa y privacidad del chat.

## Pendiente / límites conocidos
- La integración real con ECONOMY/CHARACTERS depende de que esos módulos registren sus pasarelas.
- Los observadores de Grietas, ofrendas y civilizaciones se alimentan desde esos módulos; aquí solo se detectan muertes repetidas, jefes (≥100 de vida), logros, cambios de mundo y ofrendas.
- Los iconos de `rewards` son provisionales.
