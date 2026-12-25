# PawCoach build contract — ALL lanes read this first

Native Android, Kotlin + Jetpack Compose Material3. Package `com.krish.pawcoach`.
minSdk 26, target/compile 35, JDK 17. NO INTERNET permission, no login, no analytics.
Seed content asset: `app/src/main/assets/seed-content.json` (already copied).
Dependencies available (already in app/build.gradle.kts — do NOT edit gradle files):
Compose BOM 2024.12.01 (ui, foundation, material3, animation), activity-compose,
lifecycle-viewmodel-compose, lifecycle-runtime-compose, datastore-preferences,
work-runtime-ktx, core-ktx, billing-ktx 7.1.1, gson, junit (test).
No navigation-compose (custom stack), no Room, no material-icons (custom Canvas icons).

Design system: deep teal #1B5E5A primary, warm amber #F59E0B accent, cream #FCF9F4
background, soft rounded cards (24dp), generous spacing, large type (body >=16sp),
48dp min targets, warm/calm/expert. Dark mode proper brand variant.
Placeholder brand PawCoach, sample dog Milo. Seed content labelled placeholder.

Already written by coordinator (do not edit):
- `data/Models.kt` — ContentPack + all content/user data classes. READ IT.
- `ui/Nav.kt` — `Tab` enum + `Route` sealed interface.
- gradle files, seed asset.

## ViewModel API (coordinator implements in `PawViewModel.kt`, package com.krish.pawcoach)
Screens receive `vm: PawViewModel`, `nav: (Route) -> Unit`, `back: () -> Unit` as needed.
```kotlin
class PawViewModel(app: Application) : AndroidViewModel(app) {
    val state: StateFlow<AppUiState>   // AppUiState(content: ContentPack, user: UserState, loaded: Boolean)
    fun completeOnboarding(name:String, breed:String, ageGroup:String, size:String,
        goals:List<String>, issues:List<String>, minutesPerDay:Int)
    fun useDemo()
    fun addDog(name:String, breed:String, ageGroup:String, size:String, minutesPerDay:Int)
    fun switchDog(id:String)
    fun completeLesson(lessonId:String, feedback:String)  // awards points/streak/minutes/stamps
    fun toggleFavourite(id:String)
    fun toggleSolverDay(solverId:String, day:Int)          // +5 pts when checking on
    fun recordExam(scorePercent:Int)
    fun addReminder(title:String, type:String, dueInDays:Int)
    fun toggleReminder(id:String); fun deleteReminder(id:String)
    fun addDiary(title:String, note:String)
    fun addWeight(kg:Double)
    fun addWellness(answers:List<Int>)                     // score via Logic
    fun incrementClicker(); fun resetClicker()
    fun addWalk(seconds:Int, distanceMeters:Int, pee:Int, poo:Int, simulated:Boolean)
    fun setPremium(v:Boolean); fun setDarkMode(v:Int); fun setNotifications(v:Boolean)
    fun setLanguage(v:String); fun resetAll()
    fun exportBackup(): String
    fun importBackup(json:String): Boolean
}
data class AppUiState(val content: ContentPack = ContentPack(), val user: UserState = UserState(), val loaded: Boolean = false)
```
Screens collect: `val ui by vm.state.collectAsStateWithLifecycle()` (lifecycle-runtime-compose)
or collectAsState(). Helper extensions on UserState/ContentPack are in Models.kt.

## Lane 2 — data/logic (files: data/Content.kt, data/Logic.kt, data/Store.kt, tests)
```kotlin
// Content.kt
object ContentLoader { fun load(context: Context): ContentPack } // parse assets/seed-content.json via Gson, safe fallback
// Logic.kt — PURE Kotlin, no Android imports (unit-testable)
object Logic {
    fun todayEpochDay(): Long  // java.time.LocalDate.now().toEpochDay()
    fun chooseProgramme(ageGroup:String, goals:List<String>, issues:List<String>, content:ContentPack): String
    fun dailyGoalMinutes(dog:DogProfile): Int
    fun nextLesson(content:ContentPack, dog:DogProfile, progress:DogProgress): Lesson?
    fun updatedStreak(progress:DogProgress, today:Long): DogProgress // call before awarding
    fun awardSession(progress:DogProgress, lesson:Lesson, feedback:String, today:Long): DogProgress
    fun examScorePercent(answers:List<Int>, questions:List<ExamQ>): Int
    fun examPassed(percent:Int): Boolean // >=80
    fun wellnessScore(answers:List<Int>): Int // answers 0..3 each, -> 0..100
    fun walkPoints(seconds:Int, distanceMeters:Int): Int
    fun insightForDay(content:ContentPack, epochDay:Long, dogName:String): String // replace Milo with dogName
    fun stampsFor(progress:DogProgress, content:ContentPack): Set<String>
    fun encodeBackup(user:UserState): String   // Gson + wrapper {app:"pawcoach",version:1,user:...}
    fun decodeBackup(json:String): UserState?  // null on invalid/foreign
    fun demoState(content:ContentPack, today:Long): UserState // Milo, some progress/reminders/streak
    fun seedReminders(content:ContentPack, dogId:String, today:Long): List<Reminder>
}
// Store.kt
class PawStore(context: Context) {
    val userFlow: Flow<UserState?>       // DataStore preferences, Gson JSON string
    suspend fun save(user: UserState)
}
```
Tests in app/src/test/java/com/krish/pawcoach/LogicTest.kt: plan choice, streak
(same day/next day/gap), award session points+completion, exam scoring+pass,
wellness, walk points, backup round-trip + invalid rejection, next lesson order.
JUnit4 only. Aim 15+ tests.

## Lane 1 — design system (files: ui/theme/Theme.kt, ui/components/Components.kt, ui/art/Art.kt)
Theme.kt: `PawTheme(dark: Boolean, content: @Composable () -> Unit)` Material3
colorScheme light+dark from brand, typography scale (display/headline/title/body
>=16sp body), shapes. Also `object PawColors` with brand tokens (Teal, TealDeep,
Amber, Cream, Ink, Sage, Coral, per-category tints list) usable in both modes.
Components.kt (package ui.components) — exact signatures:
```kotlin
@Composable fun PawCard(modifier:Modifier=Modifier, onClick:(()->Unit)?=null, content:@Composable ColumnScope.()->Unit)
@Composable fun PrimaryButton(text:String, modifier:Modifier=Modifier, enabled:Boolean=true, icon:PawIconName?=null, onClick:()->Unit)
@Composable fun SecondaryButton(text:String, modifier:Modifier=Modifier, enabled:Boolean=true, onClick:()->Unit)
@Composable fun ChipPill(text:String, selected:Boolean, onClick:()->Unit)
@Composable fun SectionTitle(title:String, modifier:Modifier=Modifier, actionText:String?=null, onAction:(()->Unit)?=null)
@Composable fun ProgressRing(progress:Float, modifier:Modifier=Modifier, size:Dp=120.dp, stroke:Dp=12.dp, centerTop:String="", centerBottom:String="")
@Composable fun PawProgressBar(progress:Float, modifier:Modifier=Modifier)
@Composable fun StatPill(icon:PawIconName, value:String, label:String, modifier:Modifier=Modifier)
@Composable fun LockBadge(premium:Boolean) // renders nothing if !premium
@Composable fun EmptyState(title:String, body:String, modifier:Modifier=Modifier, actionText:String?=null, onAction:(()->Unit)?=null)
@Composable fun AnimatedCount(value:Int, modifier:Modifier=Modifier, style:TextStyle=MaterialTheme.typography.headlineMedium)
@Composable fun ScreenHeader(title:String, subtitle:String?=null, onBack:(()->Unit)?=null, trailing:@Composable (()->Unit)?=null)
@Composable fun SelectableCard(title:String, subtitle:String?=null, selected:Boolean, modifier:Modifier=Modifier, icon:PawIconName?=null, onClick:()->Unit)
@Composable fun TraitBar(label:String, value:Int, max:Int=5) // paw-dot rating
```
Art.kt (package ui.art):
```kotlin
enum class PawIconName { Today, Train, Dog, Care, Tools, Walk, Clicker, Whistle, Search, Lock, Check, Star, Flame, Bell, Settings, Back, Play, Pause, Plus, Minus, Timer, Calendar, Book, Trophy, ChevronRight, Close, Heart, Sound, Moon, Download, Upload, Trash, Sparkle, Target, Chart }
@Composable fun PawIcon(name:PawIconName, modifier:Modifier=Modifier, tint:Color=LocalContentColor.current) // Canvas stroke icons, 24dp default, contentDescription null (decorative; parents label)
@Composable fun PawPrint(modifier:Modifier=Modifier, color:Color=...) // filled paw
@Composable fun DogIllustration(modifier:Modifier=Modifier, seed:Int=0, happy:Boolean=true) // Canvas flat dog, breed-ish variations by seed
@Composable fun DogAvatar(name:String, modifier:Modifier=Modifier, size:Dp=56.dp) // gradient circle + dog face + initial fallback ring
@Composable fun CelebrationBurst(trigger:Int, modifier:Modifier=Modifier) // paw/confetti burst when trigger changes >0
@Composable fun StreakFlame(streak:Int, modifier:Modifier=Modifier) // animated flame + count
```
Motion: spring press scale on buttons, animated ring/bar/count, subtle infinite
breathing on hero dog. All Canvas, no assets. Accessibility: semantics where meaningful.

## Lane 3 — screens A (ui/screens/Onboarding.kt, Today.kt, Train.kt, Session.kt, Detail.kt)
```kotlin
@Composable fun OnboardingScreen(vm:PawViewModel, nav:(Route)->Unit)
@Composable fun PlanSummaryScreen(vm:PawViewModel, nav:(Route)->Unit)
@Composable fun TodayScreen(vm:PawViewModel, nav:(Route)->Unit)
@Composable fun TrainScreen(vm:PawViewModel, nav:(Route)->Unit)
@Composable fun ProgrammeDetailScreen(vm:PawViewModel, id:String, nav:(Route)->Unit, back:()->Unit)
@Composable fun SessionScreen(vm:PawViewModel, lessonId:String, nav:(Route)->Unit, back:()->Unit)
@Composable fun SolverScreen(vm:PawViewModel, id:String, nav:(Route)->Unit, back:()->Unit)
@Composable fun ArticleScreen(vm:PawViewModel, id:String, nav:(Route)->Unit, back:()->Unit)
@Composable fun BreedScreen(vm:PawViewModel, id:String, nav:(Route)->Unit, back:()->Unit)
@Composable fun ExamScreen(vm:PawViewModel, nav:(Route)->Unit, back:()->Unit)
```
Onboarding: welcome (dog illustration, Start quiz / Explore demo Milo), one question
per screen with progress bar + selectable cards: name (text field), age group
(Puppy <6mo / Young 6-18mo / Adult / Senior), breed (chips from content breeds +
Mixed/Other + free text), size (S/M/L), goals multi (Calm walks, Recall, Tricks,
Good manners, Puppy basics, Less barking), issues multi (Barking, Pulling, Jumping,
Chewing, Toilet, Separation, None), minutes/day (5/10/20/30). Plan-building
animation (~1.8s paw steps) -> vm.completeOnboarding -> nav(Route.PlanSummary).
PlanSummary: reveal, programme card, first session preview, Start Day 1 ->
nav(Route.Main(Tab.Today)), premium teaser -> Paywall.
Today: greeting + dog switcher chips (+ add dog dialog), goal ring (todayMinutes/
dailyGoal), streak flame + points AnimatedCount, next session hero card -> Session,
daily insight, due reminders (<=today+1) -> Care tab, walk shortcut -> Route.Walk,
quick tools row. Designed empty states.
Train: search field, category chips (All + programme categories + Favourites),
programme cards (colour tint, days/level, progress, lock dimmed w/ title visible ->
Paywall if locked & !premium), commands horizontal row (tap -> detail dialog with
how-to), solvers list, articles, breeds. Favourite hearts.
ProgrammeDetail: hero, outcomes, day-by-day lessons done/current/locked (sequential),
certificate preview, continue CTA.
Session: HorizontalPager steps (illustration, instruction, reps target, tip),
reps counter +/-, session timer, progress dots/bar, last page feedback
(Too easy/Just right/Too hard) -> vm.completeLesson -> celebration screen
(CelebrationBurst, points earned, streak, Done / Next lesson). Haptics.
Solver: assessment questions selectable, protocol day checklist toggleSolverDay,
safety card, premium gate -> Paywall.
Article: hero, takeaways, body paragraphs, bookmark favourite.
Breed: hero, trait bars, care text, train-for-this-breed -> programme.
Exam: one question per page/card, instant feedback + explanation, score at end,
pass>=80 certificate stamp moment, recordExam, retry.

## Lane 4 — screens B + platform
Files: ui/screens/Dog.kt, Care.kt, Tools.kt, Paywall.kt, Settings.kt,
platform/Audio.kt, platform/WalkEngine.kt, platform/Notifications.kt,
platform/Billing.kt, widget/PawWidget.kt (+ res layout/xml for widget)
```kotlin
@Composable fun DogScreen(vm:PawViewModel, nav:(Route)->Unit)
@Composable fun CareScreen(vm:PawViewModel, nav:(Route)->Unit)
@Composable fun ToolsScreen(vm:PawViewModel, nav:(Route)->Unit)
@Composable fun WalkScreen(vm:PawViewModel, nav:(Route)->Unit, back:()->Unit)
@Composable fun PaywallScreen(vm:PawViewModel, nav:(Route)->Unit, back:()->Unit)
@Composable fun SettingsScreen(vm:PawViewModel, nav:(Route)->Unit, back:()->Unit)
```
Dog: profile hero (avatar, breed/age/size), stats (points/streak/lessons/walks),
skill map bars by category from completed lessons, passport stamps grid (earned vs
locked, from Logic.stampsFor + progress.stamps), certificates (exam/programme),
weight mini-chart (Canvas) if entries, settings gear -> Route.Settings, add/switch dog.
Care: wellness check-up card (5 questions 0-3 -> addWellness -> score ring + history),
reminders due/upcoming (add dialog title/type/dueInDays, toggle done, delete,
schedule notification), health diary (add/list), weight log (add/list/chart),
puppy schedule by age band, health articles -> ArticleDetail.
Tools: giant clicker button (Audio.click + haptic/vibrate + counter persist + reset),
whistle press-and-hold freq chips 14/16/18/20kHz, soothing sound play/stop
(generated), walk card -> Route.Walk, session counter tips.
Walk: start/pause/resume/finish, elapsed, distance, pace, pee/poo buttons,
points preview, permission handling (fine location + notifications), foreground
service while walking, simulated fallback labelled, finish -> vm.addWalk + summary.
Paywall: before/after, feature list, annual/monthly/lifetime selector, trial terms
clear, Restore + Skip, Billing status ("products not configured" graceful),
prototype unlock button clearly labelled -> setPremium(true).
Settings: premium status + prototype toggle, dark mode (System/Light/Dark),
notifications toggle, language selector (EN + note others coming with content packs),
export backup (SAF CreateDocument), import (SAF OpenDocument -> importBackup),
re-run quiz -> Onboarding, reset data (confirm), about/seed-content note, version.
Platform:
- Audio.kt: object PawAudio { fun click(context); fun whistleStart(freqHz:Int); fun whistleStop(); fun soothingStart(); fun soothingStop(); fun release() } AudioTrack generated tones, no assets.
- WalkEngine.kt: foreground Service + singleton StateFlow<WalkUiState>(running,paused,seconds,distanceMeters,pee,poo,simulated) with start/pause/resume/finish(context) functions; LocationManager GPS, haversine distance, simulated drift if no permission/fix; notification with elapsed. Manifest entries: coordinator adds service + permissions — tell coordinator exact class name: com.krish.pawcoach.platform.WalkService.
- Notifications.kt: scheduleReminder(context, reminder) via WorkManager OneTimeWorkRequest + Worker posting notification; cancelReminder(context,id); ensureChannel.
- Billing.kt: class BillingManager(context) with StateFlow<String> status, start(), query products pawcoach_annual/monthly/lifetime, launchPurchase(activity, productId): Boolean. Graceful when unavailable.
- Widget: RemoteViews AppWidgetProvider com.krish.pawcoach.widget.PawWidgetProvider,
  layout res/layout/widget_paw.xml, info res/xml/widget_paw_info.xml; reads
  SharedPreferences "paw_widget" keys streak/nextLesson/dogName (coordinator/VM writes),
  tap opens MainActivity. Tell coordinator receiver name.

## Rules for all lanes
- Only write your lane's files. Do not edit gradle/manifest/Models/Nav/CONTRACT.
- No INTERNET, no hardcoded secrets, no emoji as UI icons (use PawIcon).
- Compile-safe Kotlin: mind Compose API (BOM 2024.12.01, Material3), imports explicit.
- Haptics via LocalHapticFeedback. contentDescription on icon buttons.
- Report: files written + line counts + any contract deviation/coordinator TODOs
  (manifest entries, etc.). Do not run gradle (coordinator builds; RAM tight).
