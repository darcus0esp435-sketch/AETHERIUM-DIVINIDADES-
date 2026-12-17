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
Esta primera base implementa el ciclo seguro de Caída Divina y recuperación. Chat autónomo, memoria social, pactos, observación y conexión Fabric se incorporarán como módulos incrementales, sin simular cada entidad cada tick.

## Compilar
JDK 21: `gradle clean test build`
