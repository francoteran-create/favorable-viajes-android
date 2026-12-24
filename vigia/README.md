# VIGÍA Auto 0.6 — Carpeta de fotos elegible (Android 10)

## Nueva función de almacenamiento
- En **Ver archivos → Carpeta de fotos**, pulsar **Elegir carpeta** y seleccionar una carpeta del teléfono o tarjeta SD mediante el selector de Android (Storage Access Framework). Se concede permiso persistente de lectura y escritura a la carpeta elegida, no a todo el teléfono.
- A partir de entonces **cada fotografía nueva** se conserva en la carpeta privada de VIGÍA **y también se copia** en la carpeta elegida. Las fotos anteriores no se copian automáticamente. Los videos continúan en su carpeta interna.
- Las copias fuera de VIGÍA pueden ser visibles desde la Galería de Samsung y **no dependen del interruptor «Mostrar en Galería»**. Para mantenerlas privadas, utilizar «Solo interna» y desactivar «Mostrar en Galería».
- **Solo interna** desactiva las próximas copias y conserva tanto los originales como los archivos externos que ya se exportaron. La papelera interna no borra las copias externas de carpetas elegidas.
- Si la carpeta no está disponible, se expulsa una SD o falla una copia, el original continúa en VIGÍA; en el diálogo se indica el último resultado de copia.
- Esta beta se instala por separado de 0.5 para evitar problemas de firma y conservar los archivos de versiones anteriores, cada una con su propia galería.

## Prueba recomendada
1. Abrir **Ver archivos → Carpeta de fotos → Elegir carpeta**.
2. Seleccionar una carpeta, conceder autorización del selector Android.
3. Iniciar vigilancia, producir movimiento 15-20 segundos, detener. Verificar una foto JPG nueva tanto en VIGÍA como en esa carpeta.
4. Volver a **Carpeta de fotos → Solo interna** y verificar que las nuevas fotos ya no se copian, pero las anteriores siguen en su lugar.
5. Probar la tarjeta SD si está disponible; confirmar grabación con pantalla apagada en el Samsung S9+.

---

# VIGÍA Auto 0.5 — Historial de cambios

## Cambios respecto de 0.4
- VIGÍA 0.5 se instala **al lado de 0.4** (applicationId independiente). Los archivos de versiones anteriores se mantienen en sus respectivas galerías; todavía no hay importador.
- Galería privada unificada de fotos y videos, con **lista o cuadrícula de miniaturas**. Las miniaturas de videos se extraen en un hilo secundario para no congelar la interfaz.
- **Selección múltiple:** mantener presionado un archivo; tocar otros para agregarlos o quitarlos. Hay un botón Seleccionar todo. Las acciones operan por lote: enviar a papelera, restaurar y borrar definitivamente con confirmación.
- **Mostrar en Galería**: interruptor apagado inicialmente. Encendido, publica copias de los JPG y MP4 finalizados en Pictures/VIGIA y Movies/VIGIA mediante MediaStore. Apagado, elimina esas copias publicadas y conserva los originales de la app. Las copias pueden ocupar espacio extra. Archivos parciales nunca se publican.
- **Oscuridad extrema**: tras pulsar COMENZAR, el nuevo botón ofrece una cubierta superpuesta casi negra que oscurece la pantalla incluso mientras se usan otras aplicaciones. El sistema puede seguir mostrando barras/indicadores de privacidad.
- Para habilitar Oscuridad Extrema, Android pide **Mostrar sobre otras apps** y habilitar manualmente el servicio de accesibilidad «VIGÍA · restaurar pantalla» (solo filtra teclas cuando la oscuridad está activa; no lee el contenido de otras apps).
- Salida habitual: pulsar **Volumen + tres veces dentro de 3 segundos**, incluso con VIGÍA minimizada cuando el servicio de accesibilidad está activo. Salida de respaldo: **mantener presionado cualquier punto oscuro 3 segundos**. Al finalizar vigilancia se retira la cubierta automáticamente. El comportamiento físico de volumen debe validarse en el S9+.
- La cubierta reduce el brillo **aparente**, no altera la capacidad física mínima del panel ni garantiza ahorro eléctrico. Con pantalla apagada se consume menos.

## Reglas de detección y grabación que se mantienen
- El usuario debe pulsar DETECCIÓN DE MOVIMIENTOS y COMENZAR: no se inicia automáticamente.
- Detección de imágenes Camera2 y sensores. Con movimiento guarda videos MP4 sin micrófono, con JPEG cada ~5 segundos durante grabación.
- Detiene grabación luego de ~8 segundos sin movimiento, reanuda si detecta de nuevo.
- Mientras haya movimiento crea clips sucesivos de máximo 5 minutos, con una pausa potencial entre segmentos; no hay límite total de tiempo.
- Con batería del 10 % o menos, clips de 30 segundos; detiene en 5 % o menos para proteger los archivos. Espacio <250 MB también produce clips de 30 s, <100 MB detiene.
- Notificación de cámara **Check Vig**, silenciosa y con ícono de check. Oculta contenido en pantalla bloqueada cuando el sistema respeta la configuración, sin intentar ocultar el indicador obligatorio de cámara.
- Se usa el servicio de primer plano para pantalla apagada / segundo plano. **No se verificó en hardware Samsung Galaxy S9+**; el firmware puede pausar la cámara, ignorar el accesorio o finalizar el proceso.

## Validación recomendada
1. Instalá 0.5, concedé permiso de cámara, elegí DETECCIÓN DE MOVIMIENTOS y COMENZAR.
2. Verificá fotos y video en Ver archivos; cambiá a MINIATURAS y seleccioná varios archivos con pulsación prolongada.
3. Probá enviar varios a Papelera, restaurarlos y borrarlos con confirmación.
4. Activá «Mostrar en Galería» y comprobá las copias en la Galería de Samsung. Desactivá y comprobá que desaparecen las copias pero no los originales internos.
5. Con vigilancia activa, tocá OSCURIDAD EXTREMA; autorizá «Mostrar sobre otras apps» y el servicio de accesibilidad cuando Android lo solicite, volvé a VIGÍA y volvé a tocar el botón.
6. Cuando la pantalla esté casi negra, pulsá Volumen+ 3 veces en 3 s. Si falla, mantener presionada la pantalla 3 s, o usar los controles del sistema para cerrar VIGÍA.
7. Minimizá la app y comprobá detección y grabación. Repetí la prueba con la pantalla apagada. No es una cámara de seguridad certificada.

GitHub Actions compila, ejecuta unit tests y genera un APK debug. Las pruebas automáticas no sustituyen pruebas físicas de cámara y permisos.
