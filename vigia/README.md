# VIGÍA Auto 0.4 — Beta para Samsung Galaxy S9+ (Android 10)

## Flujo simplificado
- Pantalla oscura con 4 controles: DETECCIÓN DE MOVIMIENTOS (seleccionar), COMENZAR (iniciar servicio), TERMINAR (finalizar y guardar), VER ARCHIVOS (fotos, videos, papelera).
- El servicio se inicia desde una actividad visible con permiso de cámara. Se mantiene en primer plano mientras otras apps estén abiertas o la pantalla esté apagada, sujeto a las restricciones de Android y Samsung. Es importante probarlo en el equipo; no hay garantía absoluta frente a cierre forzado, optimización de batería, interferencias de otras apps, reinicio o bloqueos del firmware.
- Movimiento detectado por Camera2, acelerómetro y cambios notables de luz; al detectar actividad comienza MP4 sin audio y guarda JPEG del flujo de análisis cada 5 s mientras graba.
- Si no detecta movimiento durante 8 s, finaliza y guarda el video. Si aparece movimiento nuevo, comienza otro.
- Si persiste el movimiento, cada video dura un máximo de 5 minutos y luego genera otro segmento. **No hay límite total de tiempo**, pero cada reinicio de segmento puede tener una interrupción breve.
- Si la batería baja al 10% o menos, los segmentos pasan a 30 segundos; se detiene en nivel crítico <=5%, o con menos de 100 MB libres. Con menos de 250 MB libres también pasa a segmentos de 30 s.
- Pantalla oscura sin controles técnicos adicionales; calidad de video predeterminada alrededor de 720p (si la cámara permite).
- Archivos en carpetas de la propia app con `.nomedia`, para no incluir fotos/videos en la galería del sistema. La app muestra fotos y videos unidos por fecha y permite enviarlos a Papelera, restaurarlos y eliminarlos definitivamente.

## Notificación y privacidad
- El servicio de cámara **necesita una notificación permanente** visible en la barra y el panel del sistema cuando la pantalla está desbloqueada. No se intenta eliminar ni ocultar este requisito.
- Notificación **Check Vig**, ícono monocromático de check, prioridad baja, sin tono ni vibración. Configurada como `VISIBILITY_SECRET` para no mostrarla en pantalla de bloqueo segura; el fabricante o los ajustes del usuario podrían presentar indicadores distintos.
- Grabación automática sin micrófono, sin sonidos de notificación o vibraciones originados por la app. No puede controlar sonidos de otras aplicaciones ni del sistema.
- El modo de grabación automático se mantiene solo después de pulsar expresamente COMENZAR. No se inicia solo al arrancar el celular.

## Compilación y pruebas
- GitHub Actions ejecuta `testDebugUnitTest` y `assembleDebug` y sube un ZIP llamado `VIGIA-debug`.
- La compilación no prueba el rendimiento físico de Camera2 con ImageReader y MediaRecorder simultáneamente ni garantiza que el S9+ mantenga la cámara con la pantalla apagada.
- Instalar **VIGÍA Auto 0.4** (ID `com.vigia.app.motiontrial.v04`), en paralelo con las betas anteriores, para no modificar sus grabaciones. Cada app tiene su propia galería; al desinstalarla pueden perderse los archivos locales.

## Verificación en S9+
1. Instalar y conceder permiso para usar la cámara.
2. Pulsar DETECCIÓN DE MOVIMIENTOS y COMENZAR.
3. Mover una mano ante la cámara trasera al menos 20 segundos. Comprobar en Ver archivos que haya un MP4 y fotos JPEG.
4. Dejar de moverla 8-12 s. Repetir movimiento y comprobar que se crea otro MP4.
5. Mantener movimiento sostenido 5 minutos y verificar segmentación.
6. Apagar pantalla / minimizar la app y probar nuevamente. Revisar que «Última imagen analizada» avance al reabrir; si quedó congelada, revisar optimización de batería y mensajes de error.
7. Probar que los archivos no aparecen en Galería del teléfono y que la Papelera restaura al archivo seleccionado.
8. Pulsar TERMINAR para finalizar vigilancia y guardar archivo abierto.

Versión experimental: no es una cámara de seguridad certificada.
