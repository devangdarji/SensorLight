# Keep Parcelables, Services, Receivers, and FileProvider intact
-keepattributes *Annotation*
-keepclassmembers class * extends android.app.Service { *; }
-keepclassmembers class * extends android.content.BroadcastReceiver { *; }
-keepclassmembers class * extends android.service.quicksettings.TileService { *; }
