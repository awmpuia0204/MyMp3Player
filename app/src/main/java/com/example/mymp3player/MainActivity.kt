@Composable
fun Mp3PlayerRoot() {
    val context = LocalContext.current
    var themeMode by remember { mutableStateOf(loadThemeMode(context)) }
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val scheme = if (isDark) {
        darkColorScheme(
            primary = Color.White,
            onPrimary = Color.Black,
            secondary = Color(0xFFD4D4D4),
            onSecondary = Color.Black,
            background = Color.Black,
            surface = Color(0xFF121212),
            surfaceVariant = Color(0xFF1E1E1E),
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFFB0B0B0)
        )
    } else {
        lightColorScheme(
            primary = Color.Black,
            onPrimary = Color.White,
            secondary = Color(0xFF404040),
            onSecondary = Color.White,
            background = Color.White,
            surface = Color(0xFFF7F7F7),
            surfaceVariant = Color(0xFFEAEAEA),
            onSurface = Color(0xFF0A0A0A),
            onSurfaceVariant = Color(0xFF525252)
        )
    }
    MaterialTheme(colorScheme = scheme) {
        Mp3PlayerScreen(
            themeMode = themeMode,
            onCycleTheme = {
                val next = when (themeMode) {
                    AppThemeMode.SYSTEM -> AppThemeMode.DARK
                    AppThemeMode.DARK -> AppThemeMode.LIGHT
                    AppThemeMode.LIGHT -> AppThemeMode.SYSTEM
                }
                themeMode = next
                saveThemeMode(context, next)
                Toast.makeText(context, "Theme: ${next.label}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
