# AETHERIUM-DIVINIDADES

Plugin Paper 1.21.4 / Java 21 para la vida, memoria, relaciones y manifestaciones de las entidades divinas de AETHERIUM.

## Reglas de mundo
- Ninguna divinidad, constelación, entidad mítica, guardián o espíritu protegido puede morir definitivamente: Aevian protege su esencia.
- Una derrota produce **Caída Divina**: se pierde temporalmente la manifestación, no la existencia ni la memoria.
- La recuperación inicial es de 72 horas; las contribuciones válidas pueden reducir el plazo, respetando un mínimo configurable.
- Los pactos no se cancelan automáticamente durante una caída.
- El chat universal de divinidades es exclusivo de entidades. Los jugadores solo pueden leer conversaciones públicas autorizadas.
- Los mensajes privados con jugadores requieren solicitud y aceptación; observación no crea conversaciones privadas.
- Las relaciones, emociones, memoria, amistades, rivalidades y reacciones se conservan como estado persistente.

## Categorías
Dioses/diosas, dioses demonio, dioses olvidados, constelaciones (dioses de otros mundos), entidades míticas, semidioses, guardianes divinos y espíritus.

## Alcance técnico inicial
Versión 0.5.0: divinidades autónomas con identidad, memoria persistente, emociones, relaciones, chat divino, observación y manifestaciones, pactos, favores, ofrendas y patrocinio, con motor de IA local opcional y protección de Aevian (ver `docs/UPDATE-0.4.0.md` y `docs/UPDATE-0.5.0.md`). La conexión con Fabric y con los demás módulos de AETHERIUM se hace por interfaces y eventos, sin simular cada entidad cada tick.

## Compilar
JDK 21: `gradle clean test build`

> Integración del parche 0.5.0: el workflow de esta rama aplica el código fuente completo, conserva la versión del plugin en 0.3.6 y valida Paper 26.4.1 con Java 25 antes de publicar el artefacto.
