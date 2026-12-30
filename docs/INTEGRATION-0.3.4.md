# Integración de AETHERIUM-DIVINIDADES 0.3.4

La rama `feature/0.3.4` usa el archivo fuente `AETHERIUM-DIVINIDADES-0.5.0-src.zip` como snapshot de integración para compilar el conjunto ampliado de módulos con la versión de distribución 0.3.4.

El workflow `.github/workflows/build.yml` extrae `src/` del ZIP, conserva `build.gradle` de la rama (versión 0.3.4), ajusta la versión declarada en `plugin.yml` y compila con Java 21 y Gradle 8.12.1.

El snapshot incluye la protección inmutable de Aevian, el ciclo de Caída Divina, memoria persistente, identidades, emociones, relaciones, pactos, favores, ofrendas, chat, manifestaciones, patrocinio e IA local opcional.

Este procedimiento es una integración de compilación desde el snapshot adjunto; los fuentes expandidos todavía no están desglosados como archivos individuales en el árbol Git.
