# VIGÍA Auto Beta 0.3 · movimiento continuo y fotos

Aplicación de vigilancia local para Android 10 (Samsung Galaxy S9+), iniciada expresamente por el usuario y con notificación permanente **obligatoria** de Android mientras funciona.

## Cambios de esta versión
- Cámara2 con lector de fotogramas YUV en paralelo con la grabación H.264.
- La grabación automática comienza al detectar movimiento en imagen, teléfono o cambio importante de luz.
- Mientras siga detectándose movimiento, continúa grabando; se detiene tras **8 segundos sin movimiento** y reinicia al detectar movimiento nuevo.
- **No existe duración total máxima** en modo automático. Para evitar archivos gigantes y reducir pérdidas por corte de energía, crea un nuevo segmento cada 2 minutos mientras persista el movimiento. Con recursos bajos (batería <=15% o espacio <250 MB), segmentos de 30 segundos. Detiene y finaliza con batería <=5% o espacio <100 MB.
- **Fotografía JPEG cada aproximadamente 5 segundos durante la grabación**, mediante el ImageReader, sin sonido de obturador.
- **No graba audio**, no produce sonidos ni vibraciones deliberados de la aplicación. El servicio muestra una notificación de prioridad baja y silenciosa que no se puede eliminar sin desactivar el servicio de cámara; Android y el fabricante pueden mostrar indicadores de privacidad.
- Galería interna para ver videos y fotos.
- La app es `com.vigia.app.motiontrial.v03` y se instala en paralelo a la versión manual anterior, con carpetas de medios independientes.

## Prueba física necesaria
La compilación de GitHub comprueba únicamente errores de código y pruebas unitarias. No confirma la compatibilidad real de Camera2, ImageReader y MediaRecorder juntos en el S9+.

1. Instalar nueva APK en Galaxy S9+; iniciar con resolución **480p** y sensibilidad **media** para evitar incompatibilidades.
2. Autorizar cámara, guardar preferencias y tocar **ACTIVAR DETECCIÓN AUTOMÁTICA**.
3. Mover la mano ante la cámara y después revisar que aparezcan MP4 y JPEG en **VER GRABACIONES**.
4. Mantener movimiento más de 30 s; comprobar que el MP4 sigue grabando. Permanecer quieto al menos 8 s; debe cerrar el video.
5. Volver a generar movimiento; debe crear otro MP4.
6. Repetir con pantalla bloqueada. Ver si «Último fotograma» continúa actualizándose. La cámara con la pantalla apagada depende del comportamiento del dispositivo y de su sistema.
7. Detener vigilancia desde la app o desde la notificación permanente.

**No es una aplicación de seguridad certificada** y puede perder segundos de video cuando inicia un segmento nuevo. Los archivos incompletos se conservan como .partial; no son necesariamente reproducibles. No desinstalar sin copiar los medios, porque la carpeta propia de la app puede eliminarse.
