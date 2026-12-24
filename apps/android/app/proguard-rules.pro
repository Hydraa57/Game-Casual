# kotlinx.serialization membawa aturannya sendiri; yang ditambah di sini hanya
# nama baris supaya laporan crash di Play Console bisa dibaca.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# OkHttp menyebut penyedia TLS opsional yang memang tidak dipaketkan.
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
