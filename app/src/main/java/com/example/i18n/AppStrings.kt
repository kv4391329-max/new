package com.example.i18n

import androidx.compose.runtime.compositionLocalOf
import com.example.model.*

val LocalStrings = compositionLocalOf { AppStrings.RU }

object AppStringsProvider {
    fun get(lang: AppLanguage): AppStrings = when (lang) {
        AppLanguage.RU -> AppStrings.RU
        AppLanguage.EN -> AppStrings.EN
    }
}

fun formatTimecode(us: Long, fps: Int = 60): String {
    val safeUs = us.coerceAtLeast(0L)
    val totalSeconds = safeUs / 1_000_000L
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    val remUs = safeUs % 1_000_000L
    val frames = ((remUs * fps.coerceAtLeast(1)) / 1_000_000L).toInt().coerceIn(0, fps - 1)
    return if (hours > 0) {
        String.format("%02d:%02d:%02d:%02d", hours, minutes, seconds, frames)
    } else {
        String.format("%02d:%02d:%02d", minutes, seconds, frames)
    }
}

data class AppStrings(
    val languageCode: String,
    val appTitle: String,
    val studioSubtitle: String,
    val switchLanguage: String,
    val newProject: String,
    val createProject: String,
    val openProject: String,
    val rename: String,
    val duplicate: String,
    val delete: String,
    val cancel: String,
    val apply: String,
    val save: String,
    val close: String,
    val restoreSession: String,
    val recentProjects: String,
    val noProjectsTitle: String,
    val noProjectsHint: String,
    val projectSettings: String,
    val projectName: String,
    val aspectRatio: String,
    val resolution: String,
    val customWidth: String,
    val customHeight: String,
    val frameRate: String,
    val background: String,
    val blackBg: String,
    val transparentBg: String,
    val customColorBg: String,
    val dexBadge: String,
    val mobileBadge: String,
    val modeAuto: String,
    val modeMobile: String,
    val modeDex: String,

    // Top Menu (DeX)
    val menuFile: String,
    val menuEdit: String,
    val menuView: String,
    val menuClip: String,
    val menuSequence: String,
    val menuEffects: String,
    val menuAudio: String,
    val menuText: String,
    val menuExport: String,
    val menuSettings: String,

    // Workspace Panels
    val previewMonitor: String,
    val timelineTitle: String,
    val mediaBrowser: String,
    val propertiesPanel: String,
    val effectsPanel: String,
    val toolsPanel: String,
    val projectPanel: String,
    val layoutsTitle: String,
    val saveLayout: String,
    val keyboardShortcuts: String,

    // Media
    val importVideoPhoto: String,
    val importAudioMusic: String,
    val importLutCube: String,
    val importFont: String,
    val addSolidClip: String,
    val addToTimeline: String,
    val replaceMedia: String,
    val folderAll: String,
    val folderVideo: String,
    val folderPhoto: String,
    val folderAudio: String,
    val folderLut: String,
    val emptyMediaHint: String,

    // Timeline & Tools
    val split: String,
    val trim: String,
    val crop: String,
    val replace: String,
    val linkUnlink: String,
    val lockTrack: String,
    val hideTrack: String,
    val muteTrack: String,
    val addTrack: String,
    val zoomIn: String,
    val zoomOut: String,
    val snapping: String,
    val addMarker: String,
    val undo: String,
    val redo: String,
    val freezeFrame: String,
    val reverse: String,
    val replay: String,
    val selectTool: String,
    val razorTool: String,
    val noClipSelected: String,

    // Speed & Velocity
    val speedControl: String,
    val normalSpeed: String,
    val slowMotion: String,
    val velocityCurve: String,
    val customSpeedInput: String,
    val frameBlending: String,
    val opticalFlow: String,
    val noInterpolation: String,
    val interpolationQuality: String,
    val addPoint: String,
    val deletePoint: String,
    val saveCurvePreset: String,
    val velocityPresets: String,
    val syncAudio: String,

    // Keyframes & Animation
    val animationTitle: String,
    val keyframesTitle: String,
    val graphEditor: String,
    val addKeyframe: String,
    val copyKeyframes: String,
    val pasteKeyframes: String,
    val interpolation: String,

    // Effects
    val intensity: String,
    val durationMsLabel: String,
    val flashColor: String,
    val fadeInRatio: String,
    val fadeOutRatio: String,
    val saveEffectPreset: String,
    val copyEffects: String,
    val pasteEffects: String,

    // Masks
    val maskTitle: String,
    val addMask: String,
    val feather: String,
    val expansion: String,
    val opacity: String,
    val invertMask: String,
    val editMaskOnPreview: String,

    // Color & LUT
    val colorTitle: String,
    val exposure: String,
    val brightness: String,
    val contrast: String,
    val highlights: String,
    val shadows: String,
    val whites: String,
    val blacks: String,
    val temperature: String,
    val tint: String,
    val saturation: String,
    val vibrance: String,
    val sharpness: String,
    val fade: String,
    val vignette: String,
    val grain: String,
    val colorWheels: String,
    val rgbCurves: String,
    val hslMixer: String,
    val lutSection: String,
    val lutIntensity: String,
    val saveColorPreset: String,

    // Audio & Beats
    val audioTitle: String,
    val volume: String,
    val fadeIn: String,
    val fadeOut: String,
    val panBalance: String,
    val noiseReduction: String,
    val voiceEnhance: String,
    val audioDucking: String,
    val normalizeLoudness: String,
    val equalizer: String,
    val detectBeats: String,
    val analyzingBeats: String,
    val bpmDetected: String,

    // Text & Captions
    val textTitle: String,
    val addText: String,
    val autoCaptions: String,
    val subtitleEditor: String,
    val typography: String,
    val layoutPos: String,
    val appearance: String,
    val textAnimation: String,
    val saveTextPreset: String,
    val generateCaptions: String,
    val splitByWord: String,
    val exportSrt: String,

    // Transform & Overlay
    val transformTitle: String,
    val blendMode: String,
    val removeBackground: String,
    val chromaTolerance: String,
    val flipH: String,
    val flipV: String,
    val fitCanvas: String,
    val fillCanvas: String,
    val addAdjustmentLayer: String,
    val addEffectLayer: String,

    // Export
    val exportTitle: String,
    val codec: String,
    val format: String,
    val bitrateMbps: String,
    val audioQuality: String,
    val estimatedSize: String,
    val saveToGallery: String,
    val startExport: String,
    val cancelExport: String,
    val exportingProgress: String,
    val exportSuccess: String,
    val exportFailed: String,

    // Categories
    val catLight: String,
    val catBlur: String,
    val catDistortion: String,
    val catColor: String,
    val catCinematic: String,
    val catTransition: String
) {
    fun effectName(type: EffectType): String = if (languageCode == "RU") {
        when (type) {
            EffectType.FLASH -> "Вспышка (Flash)"
            EffectType.WHITE_FLASH -> "Белая вспышка"
            EffectType.BLACK_FLASH -> "Чёрная вспышка"
            EffectType.LIGHT_LEAK -> "Засветка (Light Leak)"
            EffectType.LENS_FLARE -> "Блик объектива"
            EffectType.GLOW -> "Свечение (Glow)"
            EffectType.BLOOM -> "Блум (Bloom)"
            EffectType.LIGHT_RAYS -> "Световые лучи"
            EffectType.GLARE -> "Отражённый блик"
            EffectType.STROBE -> "Стробоскоп"
            EffectType.FLICKER -> "Мерцание"
            EffectType.GAUSSIAN_BLUR -> "Размытие по Гауссу"
            EffectType.MOTION_BLUR -> "Размытие в движении"
            EffectType.DIRECTIONAL_BLUR -> "Направленное размытие"
            EffectType.RADIAL_BLUR -> "Радиальное размытие"
            EffectType.ZOOM_BLUR -> "Зум-размытие"
            EffectType.LENS_BLUR -> "Линзовое размытие"
            EffectType.CHROMATIC_ABERRATION -> "Хроматическая аберрация"
            EffectType.RGB_SPLIT -> "RGB-разделение"
            EffectType.GLITCH -> "Глитч (Glitch)"
            EffectType.WAVE_DISTORTION -> "Волновое искажение"
            EffectType.DISPLACEMENT -> "Смещение (Displacement)"
            EffectType.SHAKE -> "Тряска (Shake)"
            EffectType.LENS_DISTORTION -> "Искажение линзы"
            EffectType.COLOR_CORRECTION -> "Цветокоррекция"
            EffectType.COLOR_GRADING -> "Цветогрейдинг"
            EffectType.CURVES_FX -> "Кривые"
            EffectType.HSL_FX -> "HSL"
            EffectType.HUE_SHIFT -> "Сдвиг оттенка"
            EffectType.TINT_FX -> "Тонирование"
            EffectType.VIGNETTE_FX -> "Виньетка"
            EffectType.GRAIN_FX -> "Зернистость"
            EffectType.SHARPEN_FX -> "Резкость"
            EffectType.NOISE_FX -> "Цифровой шум"
            EffectType.FILM_GRAIN -> "Кинозерно"
            EffectType.FILM_BURN -> "Прожиг плёнки"
            EffectType.VHS -> "VHS-кассета"
            EffectType.RETRO_FILM -> "Ретро-плёнка"
            EffectType.CINEMATIC_GLOW -> "Кино-свечение"
            EffectType.CAMERA_SHAKE -> "Тряска камеры"
            EffectType.HANDHELD_MOVEMENT -> "Ручная съёмка"
            EffectType.TRANSITION_FADE -> "Затухание (Fade)"
            EffectType.TRANSITION_DISSOLVE -> "Растворение (Dissolve)"
            EffectType.TRANSITION_FLASH -> "Переход вспышкой"
            EffectType.TRANSITION_ZOOM -> "Зум-переход"
            EffectType.TRANSITION_SWIPE -> "Свайп-переход"
            EffectType.TRANSITION_GLITCH -> "Глитч-переход"
            EffectType.TRANSITION_BLUR -> "Размытый переход"
            EffectType.TRANSITION_LIGHT_LEAK -> "Переход засветкой"
            EffectType.TRANSITION_WHIP_PAN -> "Хлёсткая панорама (Whip Pan)"
        }
    } else {
        type.name.replace("_", " ").lowercase().split(" ").joinToString(" ") {
            it.replaceFirstChar { c -> c.uppercase() }
        }
    }

    fun maskName(type: MaskType): String = if (languageCode == "RU") {
        when (type) {
            MaskType.RECTANGLE -> "Прямоугольник"
            MaskType.CIRCLE -> "Круг"
            MaskType.ELLIPSE -> "Эллипс"
            MaskType.LINEAR -> "Линейная"
            MaskType.RADIAL -> "Радиальная"
            MaskType.POLYGON -> "Многоугольник"
            MaskType.FREEHAND -> "От руки"
            MaskType.CUSTOM_BEZIER -> "Кривая Безье"
        }
    } else {
        type.name.replace("_", " ").lowercase().split(" ").joinToString(" ") {
            it.replaceFirstChar { c -> c.uppercase() }
        }
    }

    fun velocityPresetName(preset: VelocityPresetType): String = if (languageCode == "RU") {
        when (preset) {
            VelocityPresetType.MONTAGE -> "Монтаж"
            VelocityPresetType.SMOOTH -> "Плавная"
            VelocityPresetType.SPEED_RAMP -> "Рампа скорости"
            VelocityPresetType.SLOW_IN -> "Медленный вход"
            VelocityPresetType.SLOW_OUT -> "Медленный выход"
            VelocityPresetType.FAST_IN -> "Быстрый вход"
            VelocityPresetType.FAST_OUT -> "Быстрый выход"
            VelocityPresetType.FLASH_TRANSITION -> "Вспышка-переход"
            VelocityPresetType.CINEMATIC -> "Кинематограф"
            VelocityPresetType.CUSTOM -> "Своя кривая"
        }
    } else {
        preset.name.replace("_", " ").lowercase().split(" ").joinToString(" ") {
            it.replaceFirstChar { c -> c.uppercase() }
        }
    }

    fun textAnimName(type: TextAnimationType): String = if (languageCode == "RU") {
        when (type) {
            TextAnimationType.NONE -> "Без анимации"
            TextAnimationType.FADE_IN -> "Появление (Fade In)"
            TextAnimationType.FADE_OUT -> "Исчезновение (Fade Out)"
            TextAnimationType.SLIDE_IN -> "Выезд (Slide In)"
            TextAnimationType.SLIDE_OUT -> "Уезд (Slide Out)"
            TextAnimationType.TYPEWRITER -> "Печатная машинка"
            TextAnimationType.JUMP -> "Прыжок"
            TextAnimationType.BOUNCE -> "Отскок"
            TextAnimationType.POP_UP -> "Выскакивание"
            TextAnimationType.SCALE_IN -> "Увеличение"
            TextAnimationType.SCALE_OUT -> "Уменьшение"
            TextAnimationType.CURSOR_REVEAL -> "Курсор"
            TextAnimationType.CHARACTER_REVEAL -> "По буквам"
            TextAnimationType.WORD_REVEAL -> "По словам"
            TextAnimationType.TRACKING_ANIM -> "Трекинг"
            TextAnimationType.SHAKE -> "Тряска"
            TextAnimationType.FLOATING -> "Парение"
            TextAnimationType.WIPE -> "Вытеснение"
            TextAnimationType.BLUR_IN -> "Из размытия"
            TextAnimationType.GLITCH -> "Глитч"
            TextAnimationType.FLICKER -> "Мерцание"
        }
    } else {
        type.name.replace("_", " ").lowercase().split(" ").joinToString(" ") {
            it.replaceFirstChar { c -> c.uppercase() }
        }
    }

    fun propertyName(prop: AnimatableProperty): String = if (languageCode == "RU") {
        when (prop) {
            AnimatableProperty.POSITION_X -> "Позиция X"
            AnimatableProperty.POSITION_Y -> "Позиция Y"
            AnimatableProperty.SCALE_X -> "Масштаб X"
            AnimatableProperty.SCALE_Y -> "Масштаб Y"
            AnimatableProperty.ROTATION -> "Поворот"
            AnimatableProperty.ANCHOR_X -> "Опорная точка X"
            AnimatableProperty.ANCHOR_Y -> "Опорная точка Y"
            AnimatableProperty.OPACITY -> "Непрозрачность"
            AnimatableProperty.VOLUME -> "Громкость"
            AnimatableProperty.BLUR -> "Размытие"
            AnimatableProperty.BRIGHTNESS -> "Яркость"
            AnimatableProperty.CONTRAST -> "Контраст"
            AnimatableProperty.SATURATION -> "Насыщенность"
            AnimatableProperty.TEMPERATURE -> "Температура"
            AnimatableProperty.EFFECT_INTENSITY -> "Сила эффекта"
            AnimatableProperty.MASK_EXPANSION -> "Расширение маски"
            AnimatableProperty.MASK_FEATHER -> "Растушёвка маски"
            AnimatableProperty.MASK_POS_X -> "Маска X"
            AnimatableProperty.MASK_POS_Y -> "Маска Y"
        }
    } else {
        prop.name.replace("_", " ").lowercase().split(" ").joinToString(" ") {
            it.replaceFirstChar { c -> c.uppercase() }
        }
    }

    fun shortcutName(action: ShortcutAction): String = if (languageCode == "RU") {
        when (action) {
            ShortcutAction.PLAY_PAUSE -> "Воспроизведение / Пауза"
            ShortcutAction.UNDO -> "Отменить"
            ShortcutAction.REDO -> "Повторить"
            ShortcutAction.COPY -> "Копировать"
            ShortcutAction.PASTE -> "Вставить"
            ShortcutAction.CUT -> "Вырезать"
            ShortcutAction.SELECT_ALL -> "Выделить всё"
            ShortcutAction.DELETE_SELECTED -> "Удалить выбранное"
            ShortcutAction.SPLIT_AT_PLAYHEAD -> "Разрезать по курсору"
            ShortcutAction.TOOL_SELECT -> "Инструмент выделения (V)"
            ShortcutAction.TOOL_RAZOR -> "Лезвие (C)"
            ShortcutAction.ADD_MARKER -> "Добавить маркер"
            ShortcutAction.MARK_IN -> "Точка входа (In)"
            ShortcutAction.MARK_OUT -> "Точка выхода (Out)"
            ShortcutAction.REVERSE_PLAY -> "Обратное воспроизведение"
            ShortcutAction.PAUSE_KEY -> "Стоп / Пауза"
            ShortcutAction.FORWARD_PLAY -> "Ускоренное воспроизведение"
            ShortcutAction.ZOOM_IN -> "Увеличить таймлайн"
            ShortcutAction.ZOOM_OUT -> "Уменьшить таймлайн"
            ShortcutAction.GO_START -> "В начало"
            ShortcutAction.GO_END -> "В конец"
            ShortcutAction.PREV_FRAME -> "Предыдущий кадр"
            ShortcutAction.NEXT_FRAME -> "Следующий кадр"
            ShortcutAction.SAVE_PROJECT -> "Сохранить проект"
            ShortcutAction.NEW_PROJECT -> "Новый проект"
            ShortcutAction.OPEN_PROJECT -> "Открыть проект"
            ShortcutAction.EXPORT_PROJECT -> "Экспорт"
        }
    } else {
        action.name.replace("_", " ").lowercase().split(" ").joinToString(" ") {
            it.replaceFirstChar { c -> c.uppercase() }
        }
    }

    companion object {
        val RU = AppStrings(
            languageCode = "RU",
            appTitle = "KinoCut Pro",
            studioSubtitle = "Профессиональная монтажная станция • Mobile & Samsung DeX",
            switchLanguage = "RU / EN",
            newProject = "Новый проект",
            createProject = "Создать проект",
            openProject = "Открыть",
            rename = "Переименовать",
            duplicate = "Дублировать",
            delete = "Удалить",
            cancel = "Отмена",
            apply = "Применить",
            save = "Сохранить",
            close = "Закрыть",
            restoreSession = "Продолжить сессию",
            recentProjects = "Проекты",
            noProjectsTitle = "Нет сохранённых проектов",
            noProjectsHint = "Создайте новый многослойный проект для Reels, YouTube или киномонтажа.",
            projectSettings = "Параметры проекта",
            projectName = "Название проекта",
            aspectRatio = "Соотношение сторон",
            resolution = "Разрешение",
            customWidth = "Ширина (px)",
            customHeight = "Высота (px)",
            frameRate = "Частота кадров (FPS)",
            background = "Фон композиции",
            blackBg = "Чёрный фон",
            transparentBg = "Прозрачный фон",
            customColorBg = "Цвет фона",
            dexBadge = "DeX Desktop",
            mobileBadge = "Mobile",
            modeAuto = "Авто (DeX)",
            modeMobile = "Mobile",
            modeDex = "Samsung DeX",
            menuFile = "Файл",
            menuEdit = "Правка",
            menuView = "Вид",
            menuClip = "Клип",
            menuSequence = "Таймлайн",
            menuEffects = "Эффекты",
            menuAudio = "Аудио",
            menuText = "Текст",
            menuExport = "Экспорт",
            menuSettings = "Настройки",
            previewMonitor = "Монитор предпросмотра",
            timelineTitle = "Таймлайн",
            mediaBrowser = "Медиабраузер",
            propertiesPanel = "Свойства",
            effectsPanel = "Эффекты",
            toolsPanel = "Инструменты",
            projectPanel = "Проект",
            layoutsTitle = "Макеты рабочего пространства",
            saveLayout = "Сохранить макет",
            keyboardShortcuts = "Горячие клавиши",
            importVideoPhoto = "Видео / Фото",
            importAudioMusic = "Аудио / Музыка",
            importLutCube = "Импорт LUT (.cube)",
            importFont = "Импорт шрифта",
            addSolidClip = "Цветовая подложка",
            addToTimeline = "На таймлайн",
            replaceMedia = "Заменить",
            folderAll = "Все",
            folderVideo = "Видео",
            folderPhoto = "Фото",
            folderAudio = "Аудио",
            folderLut = "LUT",
            emptyMediaHint = "Импортируйте видео, фото, музыку или LUT (.cube)",
            split = "Разрезать",
            trim = "Обрезать",
            crop = "Кадрировать",
            replace = "Заменить",
            linkUnlink = "Связать / Отвязать",
            lockTrack = "Блокировать",
            hideTrack = "Скрыть",
            muteTrack = "Заглушить",
            addTrack = "Дорожка",
            zoomIn = "Приблизить",
            zoomOut = "Отдалить",
            snapping = "Магнит",
            addMarker = "Маркер",
            undo = "Отмена",
            redo = "Повтор",
            freezeFrame = "Стоп-кадр",
            reverse = "Реверс",
            replay = "Повтор (Replay)",
            selectTool = "Выделение",
            razorTool = "Лезвие",
            noClipSelected = "Выберите клип на таймлайне для редактирования параметров",
            speedControl = "Скорость",
            normalSpeed = "Обычная",
            slowMotion = "Slow Motion",
            velocityCurve = "Кривая (Velocity)",
            customSpeedInput = "Своя скорость (x)",
            frameBlending = "Смешивание кадров",
            opticalFlow = "Optical Flow",
            noInterpolation = "Без интерполяции",
            interpolationQuality = "Качество интерполяции",
            addPoint = "+ Точка",
            deletePoint = "Удалить точку",
            saveCurvePreset = "Сохранить кривую",
            velocityPresets = "Пресеты скорости",
            syncAudio = "Синхр. аудио",
            animationTitle = "Анимация",
            keyframesTitle = "Ключевые кадры",
            graphEditor = "Редактор кривых (Graph Editor)",
            addKeyframe = "+ Ключевой кадр",
            copyKeyframes = "Копировать ключи",
            pasteKeyframes = "Вставить ключи",
            interpolation = "Интерполяция",
            intensity = "Интенсивность",
            durationMsLabel = "Длительность (мс)",
            flashColor = "Цвет вспышки",
            fadeInRatio = "Плавность входа",
            fadeOutRatio = "Плавность выхода",
            saveEffectPreset = "Сохранить пресет",
            copyEffects = "Копировать эффекты",
            pasteEffects = "Вставить эффекты",
            maskTitle = "Маски",
            addMask = "Добавить маску",
            feather = "Растушёвка (Feather)",
            expansion = "Расширение",
            opacity = "Непрозрачность",
            invertMask = "Инвертировать",
            editMaskOnPreview = "Редактировать на превью",
            colorTitle = "Цвет и LUT",
            exposure = "Экспозиция",
            brightness = "Яркость",
            contrast = "Контраст",
            highlights = "Света",
            shadows = "Тени",
            whites = "Белые",
            blacks = "Чёрные",
            temperature = "Температура",
            tint = "Оттенок",
            saturation = "Насыщенность",
            vibrance = "Красочность",
            sharpness = "Резкость",
            fade = "Выцветание (Fade)",
            vignette = "Виньетка",
            grain = "Зерно",
            colorWheels = "Цветовые круги (Lift/Gamma/Gain)",
            rgbCurves = "RGB Кривые",
            hslMixer = "HSL / Цветовой микшер",
            lutSection = "LUT-таблицы (.cube)",
            lutIntensity = "Сила LUT",
            saveColorPreset = "Сохранить цветопресет",
            audioTitle = "Аудио",
            volume = "Громкость",
            fadeIn = "Появление (Fade In)",
            fadeOut = "Затухание (Fade Out)",
            panBalance = "Баланс (L / R)",
            noiseReduction = "Шумоподавление",
            voiceEnhance = "Улучшение голоса",
            audioDucking = "Приглушение музыки (Ducking)",
            normalizeLoudness = "Нормализация громкости",
            equalizer = "Эквалайзер (5 полос)",
            detectBeats = "Определить биты (BPM)",
            analyzingBeats = "Анализ ритма...",
            bpmDetected = "BPM",
            textTitle = "Текст",
            addText = "+ Текст",
            autoCaptions = "Автосубтитры",
            subtitleEditor = "Редактор субтитров",
            typography = "Типографика",
            layoutPos = "Позиция и макет",
            appearance = "Оформление",
            textAnimation = "Анимация текста",
            saveTextPreset = "Сохранить стиль",
            generateCaptions = "Распознать речь / создать",
            splitByWord = "Разбить по словам",
            exportSrt = "Экспорт .SRT",
            transformTitle = "Трансформация",
            blendMode = "Режим наложения",
            removeBackground = "Удалить фон",
            chromaTolerance = "Порог вырезания",
            flipH = "Отразить гор.",
            flipV = "Отразить верт.",
            fitCanvas = "Вписать (Fit)",
            fillCanvas = "Заполнить (Fill)",
            addAdjustmentLayer = "+ Коррект. слой",
            addEffectLayer = "+ Слой эффектов",
            exportTitle = "Экспорт видео",
            codec = "Видеокодек",
            format = "Контейнер",
            bitrateMbps = "Битрейт (Мбит/с)",
            audioQuality = "Качество звука",
            estimatedSize = "Оценочный размер",
            saveToGallery = "Сохранить в Галерею",
            startExport = "Начать рендеринг",
            cancelExport = "Отменить экспорт",
            exportingProgress = "Рендеринг композиции...",
            exportSuccess = "Видео экспортировано",
            exportFailed = "Ошибка экспорта",
            catLight = "Свет и вспышки",
            catBlur = "Размытие",
            catDistortion = "Искажение",
            catColor = "Цвет",
            catCinematic = "Кино",
            catTransition = "Переходы"
        )

        val EN = AppStrings(
            languageCode = "EN",
            appTitle = "KinoCut Pro",
            studioSubtitle = "Professional Editing Workstation • Mobile & Samsung DeX",
            switchLanguage = "EN / RU",
            newProject = "New Project",
            createProject = "Create Project",
            openProject = "Open",
            rename = "Rename",
            duplicate = "Duplicate",
            delete = "Delete",
            cancel = "Cancel",
            apply = "Apply",
            save = "Save",
            close = "Close",
            restoreSession = "Restore Last Session",
            recentProjects = "Projects",
            noProjectsTitle = "No Projects Yet",
            noProjectsHint = "Create a multi-track project for Reels, YouTube, or cinema editing.",
            projectSettings = "Project Settings",
            projectName = "Project Name",
            aspectRatio = "Aspect Ratio",
            resolution = "Resolution",
            customWidth = "Width (px)",
            customHeight = "Height (px)",
            frameRate = "Frame Rate (FPS)",
            background = "Background",
            blackBg = "Black Background",
            transparentBg = "Transparent Background",
            customColorBg = "Background Color",
            dexBadge = "DeX Desktop",
            mobileBadge = "Mobile",
            modeAuto = "Auto (DeX)",
            modeMobile = "Mobile",
            modeDex = "Samsung DeX",
            menuFile = "File",
            menuEdit = "Edit",
            menuView = "View",
            menuClip = "Clip",
            menuSequence = "Sequence",
            menuEffects = "Effects",
            menuAudio = "Audio",
            menuText = "Text",
            menuExport = "Export",
            menuSettings = "Settings",
            previewMonitor = "Preview Monitor",
            timelineTitle = "Timeline",
            mediaBrowser = "Media Browser",
            propertiesPanel = "Properties",
            effectsPanel = "Effects",
            toolsPanel = "Tools",
            projectPanel = "Project",
            layoutsTitle = "Workspace Layouts",
            saveLayout = "Save Layout",
            keyboardShortcuts = "Keyboard Shortcuts",
            importVideoPhoto = "Video / Photo",
            importAudioMusic = "Audio / Music",
            importLutCube = "Import LUT (.cube)",
            importFont = "Import Font",
            addSolidClip = "Color Matte",
            addToTimeline = "Add to Timeline",
            replaceMedia = "Replace",
            folderAll = "All",
            folderVideo = "Video",
            folderPhoto = "Photo",
            folderAudio = "Audio",
            folderLut = "LUT",
            emptyMediaHint = "Import video, photo, music, or .cube LUT files",
            split = "Split",
            trim = "Trim",
            crop = "Crop",
            replace = "Replace",
            linkUnlink = "Link / Unlink",
            lockTrack = "Lock",
            hideTrack = "Hide",
            muteTrack = "Mute",
            addTrack = "Track",
            zoomIn = "Zoom In",
            zoomOut = "Zoom Out",
            snapping = "Snapping",
            addMarker = "Marker",
            undo = "Undo",
            redo = "Redo",
            freezeFrame = "Freeze Frame",
            reverse = "Reverse",
            replay = "Replay",
            selectTool = "Select",
            razorTool = "Razor",
            noClipSelected = "Select a clip on the timeline to inspect properties",
            speedControl = "Speed",
            normalSpeed = "Normal",
            slowMotion = "Slow Motion",
            velocityCurve = "Velocity Curve",
            customSpeedInput = "Custom Speed (x)",
            frameBlending = "Frame Blending",
            opticalFlow = "Optical Flow",
            noInterpolation = "None",
            interpolationQuality = "Interpolation Quality",
            addPoint = "+ Point",
            deletePoint = "Delete Point",
            saveCurvePreset = "Save Curve",
            velocityPresets = "Velocity Presets",
            syncAudio = "Sync Audio",
            animationTitle = "Animation",
            keyframesTitle = "Keyframes",
            graphEditor = "Graph Editor",
            addKeyframe = "+ Keyframe",
            copyKeyframes = "Copy Keys",
            pasteKeyframes = "Paste Keys",
            interpolation = "Interpolation",
            intensity = "Intensity",
            durationMsLabel = "Duration (ms)",
            flashColor = "Flash Color",
            fadeInRatio = "Ease In",
            fadeOutRatio = "Ease Out",
            saveEffectPreset = "Save Preset",
            copyEffects = "Copy Effects",
            pasteEffects = "Paste Effects",
            maskTitle = "Mask",
            addMask = "Add Mask",
            feather = "Feather",
            expansion = "Expansion",
            opacity = "Opacity",
            invertMask = "Invert",
            editMaskOnPreview = "Edit on Preview",
            colorTitle = "Color & LUT",
            exposure = "Exposure",
            brightness = "Brightness",
            contrast = "Contrast",
            highlights = "Highlights",
            shadows = "Shadows",
            whites = "Whites",
            blacks = "Blacks",
            temperature = "Temperature",
            tint = "Tint",
            saturation = "Saturation",
            vibrance = "Vibrance",
            sharpness = "Sharpness",
            fade = "Fade",
            vignette = "Vignette",
            grain = "Grain",
            colorWheels = "Color Wheels (Lift/Gamma/Gain)",
            rgbCurves = "RGB Curves",
            hslMixer = "HSL / Color Mixer",
            lutSection = "LUTs (.cube)",
            lutIntensity = "LUT Intensity",
            saveColorPreset = "Save Color Preset",
            audioTitle = "Audio",
            volume = "Volume",
            fadeIn = "Fade In",
            fadeOut = "Fade Out",
            panBalance = "Balance (L / R)",
            noiseReduction = "Noise Reduction",
            voiceEnhance = "Voice Enhance",
            audioDucking = "Audio Ducking",
            normalizeLoudness = "Normalize Loudness",
            equalizer = "5-Band Equalizer",
            detectBeats = "Detect Beats (BPM)",
            analyzingBeats = "Analyzing beats...",
            bpmDetected = "BPM",
            textTitle = "Text",
            addText = "+ Text",
            autoCaptions = "Auto Captions",
            subtitleEditor = "Subtitle Editor",
            typography = "Typography",
            layoutPos = "Position & Layout",
            appearance = "Appearance",
            textAnimation = "Text Animation",
            saveTextPreset = "Save Text Preset",
            generateCaptions = "Speech Recognition / Generate",
            splitByWord = "Split by Word",
            exportSrt = "Export .SRT",
            transformTitle = "Transform",
            blendMode = "Blend Mode",
            removeBackground = "Remove Background",
            chromaTolerance = "Key Tolerance",
            flipH = "Flip H",
            flipV = "Flip V",
            fitCanvas = "Fit",
            fillCanvas = "Fill",
            addAdjustmentLayer = "+ Adj. Layer",
            addEffectLayer = "+ Effect Layer",
            exportTitle = "Export Video",
            codec = "Codec",
            format = "Format",
            bitrateMbps = "Bitrate (Mbps)",
            audioQuality = "Audio Quality",
            estimatedSize = "Estimated Size",
            saveToGallery = "Save to Gallery",
            startExport = "Start Export",
            cancelExport = "Cancel Export",
            exportingProgress = "Rendering composition...",
            exportSuccess = "Export Completed",
            exportFailed = "Export Failed",
            catLight = "Light & Flash",
            catBlur = "Blur",
            catDistortion = "Distortion",
            catColor = "Color",
            catCinematic = "Cinematic",
            catTransition = "Transitions"
        )
    }
}
