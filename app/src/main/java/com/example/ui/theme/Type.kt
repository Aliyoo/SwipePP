package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Editorial 衬线（拉丁美术字专用：品牌字标 SwipePP、纯数字装饰）。
 * 字重规格：家族只注册 Normal(400) ~ Bold(700)，无 Black(900) 字面（res/font 仅一个
 * playfair_display.ttf）；任何 FontWeight.Black(900) 请求都会由 Compose 家族解析回落到
 * Bold(700) 渲染。因此美术字一律显式请求 FontWeight.Bold —— 代码即真值。
 *
 * 注意：Playfair 无汉字字形 —— 中文展示字一律改用 [DecoDisplayFontFamily]，
 * 否则汉字会回退系统黑体、丢失画报美术字语感。
 */
val EditorialSerifFontFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display, FontWeight.Medium),
    Font(R.font.playfair_display, FontWeight.SemiBold),
    Font(R.font.playfair_display, FontWeight.Bold)
)

/**
 * 站酷小薇（画报美术字·汉字展示专用，原型同源字体 ZCOOL XiaoWei，OFL 授权）。
 * 上游字体的囗封闭结构字轮廓同向绕行（TrueType nonzero 下镂空被填成实心块），
 * 经大字号逐字实证，真缺陷仅 8 字：回圃圊徊痼圄崮蛔——已用内轮廓反向修复
 * （回 呈「外环 + 内实心口」，用户确认的小薇原生设计味）；其余字形一律原生保留。
 * 字库无此字时按用户口径并入同形字：祇浐垊（思源 Bold 经 Cu2Qu）。剥离 fpgm/prep/cvt/gasp
 * 提示表保证渲染一致。单字重(400)：Bold/Medium 请求都解析到本字面。
 */
val DecoDisplayFontFamily = FontFamily(
    Font(R.font.zcool_xiaowei, FontWeight.Normal),
    Font(R.font.zcool_xiaowei, FontWeight.Medium),
    Font(R.font.zcool_xiaowei, FontWeight.SemiBold),
    Font(R.font.zcool_xiaowei, FontWeight.Bold)
)

val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold)
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

/**
 * 数据字（日期、计数、容量）。方案：字体最多三套——小薇做展示、Playfair 做大号数字、
 * 系统无衬线做其余一切；数据不再换成等宽字体，只打开等宽数字（tnum）保证对齐。
 * res/font/jetbrains_mono.ttf 不再被引用。
 */
val DecoDataFontFamily: FontFamily = FontFamily.SansSerif

/** 等宽数字特性：列内数字对齐，但字形仍是系统无衬线。 */
const val TabularNumerals = "tnum"

// Material and direct editorial styles share these values without depending on the
// order in which the TypeKt file and DecoType singleton are first initialized.
private fun xiaowei(size: Int, leading: Int, tracking: Float = 0f) = TextStyle(
    fontFamily = DecoDisplayFontFamily, fontWeight = FontWeight.Normal,
    fontSize = size.sp, lineHeight = leading.sp, letterSpacing = tracking.sp
)
private val editorialHero = xiaowei(30, 37, 0.3f)
private val editorialPage = xiaowei(21, 27, 0.2f)
private val editorialHeading = xiaowei(17, 22)

private val MonoNumericDataRun = Regex("""[0-9]+(?:[.:][0-9]+)*(?:\s?(?:KB|MB|GB|s))?""")

/**
 * 历史名称保留以免调用处大面积改动：数字不再换成等宽字体（方案「去掉等宽数字替换」），
 * 只给数字段打开等宽数字特性，让中文与数字同属一套系统字体。
 */
fun monoNumericDataAnnotatedString(text: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    MonoNumericDataRun.findAll(text).forEach { match ->
        append(text.substring(cursor, match.range.first))
        withStyle(SpanStyle(fontFeatureSettings = TabularNumerals)) {
            append(match.value)
        }
        cursor = match.range.last + 1
    }
    append(text.substring(cursor))
}

/**
 * 画报编辑字阶。小薇用于题头、分章、作品标题和导航版签；图注和整理流程的可操作文案使用系统字体；说明、数据和输入保留功能字。
 * 印刷封面、月份印章允许艺术字号，语义文本优先用这些字阶。
 */
object DecoType {
    val Hero get() = editorialHero
    val Page get() = editorialPage
    val Sheet = xiaowei(24, 30, 0.2f)
    val Heading get() = editorialHeading
    val Section = xiaowei(15, 20)
    /** Place names need the same editorial voice on a map, in its index and in a photo. */
    val Place = xiaowei(16, 22)
    val Stamp = xiaowei(12, 16, 0.2f)
    val Navigation = xiaowei(14, 18, 0.2f)
    val Action = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
    val Control = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp)
    val ActionCompact = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
    val Meta get() = FlipYearTypography.labelMedium
    // 私人影集的短题记/图注走系统宋体感；密集操作说明仍使用 Control/Meta 的黑体。
    val Reading = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 20.sp
    )
    val RowTitle get() = FlipYearTypography.titleSmall
    val Data = TextStyle(
        fontFamily = DecoDataFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = TabularNumerals
    )
}

val FlipYearTypography = Typography(
    // Pure sculptural display numerals (Monograph Year 2026, Spread Month 01..12)
    displayLarge = TextStyle(
        fontFamily = EditorialSerifFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 46.sp,
        lineHeight = 50.sp,
        letterSpacing = (-1.0).sp
    ),
    displayMedium = TextStyle(
        fontFamily = EditorialSerifFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.6).sp
    ),
    // Editorial headings include real CJK glyphs; Material body/control roles stay neutral.
    headlineLarge = editorialHero.copy(fontSize = 26.sp, lineHeight = 32.sp),
    headlineMedium = editorialPage,
    headlineSmall = editorialHeading,
    titleLarge = editorialHeading,
    titleMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    // Unified crisp UI button, chip, and badge labels (no monospace clash with CJK)
    labelLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.15.sp
    )
)

