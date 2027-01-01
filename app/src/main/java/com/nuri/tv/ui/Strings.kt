package com.nuri.tv.ui

data class Strings(
    val home: String, val live: String, val movies: String, val series: String,
    val favorites: String, val search: String, val multiView: String, val settings: String,
    val favoritesTitle: String, val recent: String, val sportsNow: String,
    val continueWatching: String, val now: String, val next: String, val guide: String,
    val setupTitle: String, val server: String, val username: String, val password: String,
    val m3uUrl: String, val connect: String, val useM3u: String, val demoMode: String,
    val connecting: String, val connectionFailed: String, val credentialsNote: String,
    val language: String, val showAllCategories: String, val showAllHint: String,
    val buffer: String, val bufferHint: String, val refreshContent: String,
    val disconnect: String, val refreshed: String, val refreshing: String,
    val searchHint: String, val noResults: String, val noFavorites: String,
    val longPressFavorite: String, val previousChannel: String, val audio: String,
    val subtitles: String, val off: String, val close: String, val play: String,
    val episodes: String, val season: String, val multiPick: String, val startMulti: String,
    val multiHint: String, val streamBlocked: String, val playbackError: String,
    val moveUp: String, val moveDown: String, val remove: String, val allCategories: String,
    val loading: String, val emptyLibrary: String, val seconds: String,
    val showAll: String, val showHebrewOnly: String
)

val EnStrings = Strings(
    home = "Home", live = "Live TV", movies = "Movies", series = "Series",
    favorites = "Favorites", search = "Search", multiView = "Multi-view", settings = "Settings",
    favoritesTitle = "Favorites", recent = "Recently watched", sportsNow = "Sports now",
    continueWatching = "Continue watching", now = "Now", next = "Next", guide = "Guide",
    setupTitle = "Connect your IPTV account", server = "Server (http://host:port)",
    username = "Username", password = "Password", m3uUrl = "M3U URL (optional backup)",
    connect = "Connect with Xtream", useM3u = "Use M3U URL", demoMode = "Explore demo data",
    connecting = "Connecting and loading channels...",
    connectionFailed = "Connection failed. Check server, username and password.",
    credentialsNote = "Details are stored encrypted on this TV only and sent only to your provider.",
    language = "Language / שפה", showAllCategories = "Show all categories",
    showAllHint = "Off: Hebrew/Israel categories only (default). On: everything from the provider.",
    buffer = "Live buffer", bufferHint = "Bigger buffer = fewer freezes, slower channel change.",
    refreshContent = "Refresh channels, VOD and guide", disconnect = "Disconnect account",
    refreshed = "Content refreshed", refreshing = "Refreshing...",
    searchHint = "Search channels, movies, series...", noResults = "No results",
    noFavorites = "No favorites yet. Long-press OK on a channel to add it.",
    longPressFavorite = "Long-press OK: favorite",
    previousChannel = "Previous channel", audio = "Audio", subtitles = "Subtitles",
    off = "Off", close = "Close", play = "Play", episodes = "Episodes", season = "Season",
    multiPick = "Pick 2 or 4 channels", startMulti = "Start multi-view",
    multiHint = "Arrows move between screens. Sound comes from the selected screen. " +
        "If your account allows watching on one device only, extra streams may be blocked by the provider.",
    streamBlocked = "Stream blocked or unavailable. Your provider may allow only one active stream.",
    playbackError = "Playback error",
    moveUp = "Up", moveDown = "Down", remove = "Remove", allCategories = "All",
    loading = "Loading...", emptyLibrary = "Nothing here yet. Refresh content in Settings.",
    seconds = "sec", showAll = "Show all", showHebrewOnly = "Hebrew only"
)

val HeStrings = Strings(
    home = "בית", live = "שידור חי", movies = "סרטים", series = "סדרות",
    favorites = "מועדפים", search = "חיפוש", multiView = "מולטי־וויו", settings = "הגדרות",
    favoritesTitle = "מועדפים", recent = "נצפו לאחרונה", sportsNow = "ספורט עכשיו",
    continueWatching = "המשך צפייה", now = "עכשיו", next = "הבא", guide = "לוח שידורים",
    setupTitle = "חיבור חשבון ה־IPTV שלך", server = "שרת (http://host:port)",
    username = "שם משתמש", password = "סיסמה", m3uUrl = "כתובת M3U (גיבוי, לא חובה)",
    connect = "התחברות עם Xtream", useM3u = "שימוש ב־M3U", demoMode = "סיור בנתוני הדגמה",
    connecting = "מתחבר וטוען ערוצים...",
    connectionFailed = "החיבור נכשל. בדוק שרת, שם משתמש וסיסמה.",
    credentialsNote = "הפרטים נשמרים מוצפנים בטלוויזיה הזו בלבד ונשלחים רק לספק שלך.",
    language = "שפה / Language", showAllCategories = "הצגת כל הקטגוריות",
    showAllHint = "כבוי: רק קטגוריות Hebrew/ישראל (ברירת מחדל). דלוק: הכול מהספק.",
    buffer = "באפר לשידור חי", bufferHint = "באפר גדול יותר = פחות תקיעות, החלפת ערוץ איטית יותר.",
    refreshContent = "רענון ערוצים, VOD ולוח שידורים", disconnect = "ניתוק חשבון",
    refreshed = "התוכן רוענן", refreshing = "מרענן...",
    searchHint = "חיפוש ערוצים, סרטים, סדרות...", noResults = "אין תוצאות",
    noFavorites = "אין מועדפים עדיין. לחיצה ארוכה על OK בערוץ מוסיפה אותו.",
    longPressFavorite = "לחיצה ארוכה על OK: מועדף",
    previousChannel = "ערוץ קודם", audio = "שמע", subtitles = "כתוביות",
    off = "כבוי", close = "סגירה", play = "נגן", episodes = "פרקים", season = "עונה",
    multiPick = "בחירת 2 או 4 ערוצים", startMulti = "התחלת מולטי־וויו",
    multiHint = "החיצים עוברים בין המסכים. השמע מהמסך הנבחר. " +
        "אם החשבון מאפשר צפייה במכשיר אחד בלבד, הספק עלול לחסום סטרימים נוספים.",
    streamBlocked = "הסטרים חסום או לא זמין. ייתכן שהספק מאפשר סטרים פעיל אחד בלבד.",
    playbackError = "שגיאת ניגון",
    moveUp = "למעלה", moveDown = "למטה", remove = "הסרה", allCategories = "הכול",
    loading = "טוען...", emptyLibrary = "אין כאן כלום עדיין. רענן תוכן בהגדרות.",
    seconds = "שנ׳", showAll = "הצג הכל", showHebrewOnly = "רק עברית"
)

fun stringsFor(language: String): Strings = if (language == "he") HeStrings else EnStrings
