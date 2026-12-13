# Geräteprüfung · V0.1

Die Aufnahme zeigt das tatsächlich gerenderte Hauptmenü des APK-Builds `83f169e` auf dem Android-15-Emulator im Flugmodus. Die Auflösung beträgt 720 × 1600 Pixel bei 320 dpi. Das entspricht 360 dp Breite im Hochformat. In dieser Vorabnahme fiel der zu dunkle Schriftzug auf. Der finale Build verwendet eine helle Textfarbe und einen dunklen Android-Startbildschirm. [Hauptmenü der Vorabnahme](01-hauptmenue-vorabnahme.png)

Der Software-Emulator hatte wiederholte Startzeitüberschreitungen in Android-Systemdiensten. Die beiden instrumentierten Läufe beendeten ihre jeweiligen Prozesse vor einem vollständigen Testergebnis.

```text
INSTRUMENTATION_RESULT: shortMsg=Process crashed.
INSTRUMENTATION_CODE: 0
```

Der vollständige Navigationslauf, der Spielablauf auf dem Gerät, Rotation und Wiederherstellung nach Prozessende bleiben Bestandteil der Geräteabnahme. Die automatisierten JVM-Prüfungen sind im [Implementierungsstand](../IMPLEMENTATION_STATUS.md) dokumentiert.
