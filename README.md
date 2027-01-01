# Nuri TV 🖤💛

אפליקציית IPTV אישית, מהירה ובלי פרסומות, לטלוויזיית Google TV / Android TV.
נבנתה עבור אור נורי לצפייה בספורט במן־קייב, בעיצוב צהוב־שחור בית"רי.

A fast, ad-free personal IPTV player for Google TV / Android TV.
Built for Or Nuri for sports viewing, in Beitar yellow-black.

## מה יש בפנים / Features

- חיבור **Xtream Codes** כראשי, **M3U URL** כגיבוי. הפרטים נשמרים מוצפנים במכשיר בלבד.
- ברירת מחדל: רק קטגוריות **Hebrew/ישראל**. בסוף רשימת הקטגוריות יש כפתור **הצג הכל / Show all** שפותח את שאר המדינות.
- מסך בית: מועדפים, ספורט עכשיו לפי EPG, נצפו לאחרונה, המשך צפייה.
- EPG: עכשיו/הבא על כל ערוץ + לוח שידורים לערוץ נבחר (XMLTV, עם גיבוי short EPG).
- מועדפים: רשימה אחת, לחיצה ארוכה על OK, שינוי סדר למעלה/למטה.
- נגן Media3/ExoPlayer: זפינג בחיצים למעלה/למטה, חזרה לערוץ הקודם בלחיצה, גודל באפר בהגדרות, בחירת שמע וכתוביות.
- **Multi-view**: 2 או 4 מסכים. רק הערוץ שבפוקוס מוציא סאונד, כל השאר מושתקים לגמרי. מעבר פוקוס בחיצים מעביר את הסאונד מיידית.
  שים לב: אם החשבון מאפשר צפייה במכשיר אחד בלבד, הספק עלול לחסום סטרימים נוספים, והאפליקציה תציג הודעה ברורה. אין ניסיון לעקוף מגבלת ספק.
- VOD: סרטים וסדרות, קטגוריות, פרקים, חיפוש, המשך צפייה, שמע וכתוביות.
- חיפוש מהיר בערוצים וב־VOD.
- ממשק אנגלית/עברית עם החלפה בהגדרות, RTL מלא בעברית.
- מטמון Room מקומי לערוצים, קטגוריות, VOD ו־EPG, אז הפתיחה מיידית.
- בלי פרסומות, בלי מעקבים, בלי חשבון אצלנו.

## בנייה / Build

דרישות: JDK 17, Android SDK עם platform 34 ו־build-tools 34.

הדרך הקלה: הורד את ה־APK המוכן מה־Releases של הריפו (נבנה אוטומטית ב־GitHub Actions בכל דחיפה ל־main).

בנייה מקומית (צריך Gradle 8.7 מותקן, או לייצר wrapper עם `gradle wrapper`):

```bash
gradle assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk

gradle testDebugUnitTest lintDebug
```

אם ה־SDK לא במיקום סטנדרטי, צור `local.properties` (לא נכנס ל־git):

```properties
sdk.dir=/path/to/android-sdk
```

## התקנה בטלוויזיה (Sideload) / Install on the TV

1. העתק את `app-debug.apk` לדיסק־און־קי, או שלח אותו לטלוויזיה באפליקציית העברת קבצים.
2. בטלוויזיה: הגדרות ← אפליקציות ← גישה מיוחדת לאפליקציות ← התקנת אפליקציות לא ידועות ← אפשר לאפליקציית מנהל הקבצים שבה אתה משתמש.
   (ב־Google TV הנתיב המדויק יכול להשתנות מעט לפי היצרן.)
3. פתח את ה־APK ממנהל הקבצים והתקן.
4. פתח את **Nuri TV** מרשימת האפליקציות.
5. במסך החיבור הזן שרת, שם משתמש וסיסמה של Xtream Codes (או M3U URL), ולחץ התחברות.
   הפרטים נשמרים מוצפנים בטלוויזיה בלבד.
6. רוצה רק לראות את הממשק בלי חשבון? לחץ **סיור בנתוני הדגמה**.

עדכון גרסה: בנה APK חדש והתקן מעל הקיים, ההגדרות והמועדפים נשמרים.

## מבנה הפרויקט / Project layout

```
app/src/main/java/com/nuri/tv/
  MainActivity.kt
  data/     XtreamApi, M3uParser, XmltvParser, Room cache, encrypted settings, Repository
  player/   PlayerScreen (zapping, previous channel, tracks), MultiViewScreen
  ui/       App screens, strings EN/HE, theme
app/src/test/  unit tests for parsers, Hebrew filter, EPG logic
```

## פרטיות / Privacy

- אין שרת שלנו, אין אנליטיקס, אין פרסומות.
- האפליקציה מדברת רק עם שרת הספק שהזנת ועם כתובות הלוגו/פוסטרים שהספק מחזיר.
- פרטי החיבור מוצפנים ב־EncryptedSharedPreferences עם מפתח ב־Android Keystore.

## מגבלות ידועות / Known limits

- גרסה ראשונה: לא נבדקה על טלוויזיה אמיתית או מול חשבון ספק אמיתי.
- Multi-view תלוי במגבלת הסטרימים של הספק.
- הקלטות ו־Catch-up לא בגרסה הזו.
- סמסונג (Tizen) לא נתמך; אותו קוד Android יעבוד בטלפון/טאבלט וטלוויזיות Android אחרות.
