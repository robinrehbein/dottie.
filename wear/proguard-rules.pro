# R8-Regeln für die Wear-App.
#
# Enum-Konstanten behalten ihre Klartext-Namen automatisch über
# Enum.<init>(String, int); values()/valueOf() bleiben für Prefs- und
# Data-Layer-Lookups (Skin, Welt, Ton, Spur) erhalten. Der restliche
# App-, Core- und Sync-Code darf von R8 voll optimiert und geschrumpft
# werden.
-keepclassmembers enum de.robinrehbein.punkt.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Play Billing, Play Services und AndroidX bringen ihre eigenen
# Consumer-Regeln mit; hier ist nichts weiter nötig.

# Absturzberichte aus dem Store brauchen Zeilennummern; den Dateinamen
# ersetzt R8, die Mapping-Datei im Bundle löst ihn wieder auf.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
