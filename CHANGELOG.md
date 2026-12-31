# Registro de cambios

## 0.3.7 — Favores autónomos solicitados por las divinidades
- Integra la funcionalidad del parche 0.6.0 sobre la base 0.3.6.
- Las divinidades proponen favores según dominio, personalidad, interés y favorabilidad.
- Añade avisos para aceptar o rechazar propuestas.
- La finalización se valida con acontecimientos observados por el servidor; el jugador no puede declararla por sí mismo.
- Los avisos no respondidos caducan sin penalización y cierran el favor pendiente.
- Configuración `favors.autonomous` y `favors.deadline-days`.

## 0.5.0 — Divinidades autónomas
- Emociones con decaimiento, grafo de relaciones entre divinidades y objetivos persistentes.
- Motor de decisión local por utilidad (personalidad + ánimo + contexto), con el silencio como opción válida.
- Motor de IA local asíncrono (Ollama y llama.cpp): cola con prioridad, concurrencia limitada, caché, reconexión automática, filtro de salida y alternativa local sin IA.
- Percepción del mundo, 7 niveles de interés por jugador y manifestaciones narrativas (anónima, parcial, identificada, directa) con título, icono, sonido, anti-spam y preferencias por jugador.
- Chat divino autónomo (universal, privado, grupo, reunión, temático) persistente, sobre hechos reales del servidor, con consecuencias reales.
- Chat privado jugador-divinidad tras invitación aceptada (`/divinvite`, `/divmsg`).
- Pactos (proponer, negociar, renovar, cumplir, romper, expirar), favores, ofrendas y favorabilidad contextual.
- Patrocinio sin pacto con presupuesto propio, libro de transacciones, entrega segura sin duplicados, entregas pendientes y patrocinio recurrente.
- Interfaces `EconomyGateway`, `ItemDeliveryGateway` y `CharactersGateway`.
- Administración ampliada: mente, objetivos, relaciones, eventos, autonomía, IA (estado, suspensión, modelo), rendimiento, pactos, patrocinio y favorabilidad.
- Mantenimiento diario: respaldo automático con rotación y limpieza de transcripciones antiguas.
- Ficha de divinidad (`/divinidad`): cuadro de retrato, cuadro de texto y botones operativos de contrato, sello y estigma.
- Avisos con ventana (`/divaviso`): regalos y propuestas de servicio con retrato, diálogo y Aceptar/Rechazar; los regalos solo se entregan si se aceptan.
- Herramienta `tools/make_card_assets.py` para generar los gráficos y la fuente del diálogo.
- Resource pack con 18 iconos y la fuente `aetherium:divinities` (los 6 de `rewards` son provisionales).
- Workflow de GitHub Actions: compila, prueba y publica el JAR y el resource pack; con una etiqueta `vX.Y.Z` crea una Release descargable.

## 0.4.0 — Identidad, protección y memoria
- Perfiles de identidad y personalidad (`identities.yml`).
- `ProtectionGuard`: reglas inmutables de Aevian.
- Memoria persistente en SQLite con consolidación, respaldo y restauración; migración desde los YAML.
- Comandos `identity` y `memory*`.

## 0.3.3 y anteriores
Caída Divina y recuperación, relaciones, conversaciones, puentes de eventos de mercado, portales, Grietas, diplomacia y civilizaciones.
