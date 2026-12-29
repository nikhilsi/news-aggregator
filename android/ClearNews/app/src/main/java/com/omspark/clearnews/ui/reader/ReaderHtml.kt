package com.omspark.clearnews.ui.reader

/** The page's colors, written into it. A web page's own dark rules would follow the system and not the app. */
data class PageColors(
    val background: String,
    val text: String,
    val quiet: String,
    val link: String,
    val line: String,
    val box: String,
)

/**
 * The headline and source line in the page's own units, before Android scales the page by the system's text size. At
 * large sizes Android grows an app's big text less than a page's, so the app says what they should come to.
 */
data class HeaderSizes(val title: Float = 24f, val titleLine: Float = 32f, val source: Float = 12f, val sourceLine: Float = 16f)

/**
 * The reader's page: photo, headline, source line and the article (docs/android-spec.md section 8). The style is the
 * iPhone app's (ReaderWebView.swift). Scripts are off in the web view, and the policy below refuses them too.
 */
object ReaderHtml {
    /** Protocol-relative addresses in an article ("//host/photo.jpg") resolve against this. */
    const val BASE = "https://getclearnews.com/"

    /** The app answers this address with the photo it has already loaded (ReaderWebView). */
    const val TOP_PHOTO = "https://getclearnews.com/reader-top-photo"
    const val PHOTO_HEIGHT = 230
    const val WIDTH = 700

    fun page(header: ReaderHeader, content: String, photo: Boolean, colors: PageColors, fontScale: Float, sizes: HeaderSizes = HeaderSizes()): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="no-referrer">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src https: data:; style-src 'unsafe-inline'; form-action 'none'; base-uri 'none'">
<title>${escape(header.title.orEmpty())}</title>
<style>
html, body { margin: 0; padding: 0; background: ${colors.background}; }
body { font-family: sans-serif; font-size: ${(17 * fontScale).toInt()}px; line-height: 1.7; color: ${colors.text}; word-wrap: break-word; }
.column { max-width: ${WIDTH}px; margin: 0 auto; }
.words { padding: 16px; }
.words > h1 { font-size: ${sizes.title}px; line-height: ${sizes.titleLine}px; font-weight: bold; margin: 0 0 16px 0; }
.source { font-size: ${sizes.source}px; line-height: ${sizes.sourceLine}px; color: ${colors.quiet}; margin: 0 0 16px 0; }
.source + hr { margin: 0 0 16px 0; }
img { max-width: 100%; height: auto; border-radius: 8px; margin: 16px 0; }
img.top { width: 100%; height: ${PHOTO_HEIGHT}px; object-fit: cover; background: ${colors.box}; vertical-align: top; border-radius: 0; margin: 0; }
figure { margin: 16px 0; }
figure img { margin: 0; }
figcaption { font-size: 0.8em; line-height: 1.45; color: ${colors.quiet}; margin-top: 6px; }
ul, ol { margin: 0 0 16px 0; padding-left: 1.4em; }
li { margin: 0 0 6px 0; }
li p { margin: 0; }
table { display: block; max-width: 100%; overflow-x: auto; border-collapse: collapse; font-size: 0.85em; line-height: 1.45; margin: 16px 0; }
caption { text-align: left; color: ${colors.quiet}; padding-bottom: 6px; }
th, td { border: 1px solid ${colors.line}; padding: 6px 8px; text-align: left; vertical-align: top; }
th { background: ${colors.box}; }
hr { border: 0; border-top: 1px solid ${colors.line}; margin: 24px 0; }
a { color: ${colors.link}; text-decoration: none; overflow-wrap: anywhere; }
h1, h2, h3, h4, h5, h6 { line-height: 1.3; margin: 24px 0 8px 0; }
p { margin: 0 0 16px 0; }
blockquote { border-left: 3px solid ${colors.line}; margin: 16px 0; padding: 8px 16px; color: ${colors.quiet}; }
pre, code { font-size: 14px; background: ${colors.box}; border-radius: 4px; }
code { padding: 2px 4px; }
pre { padding: 12px; overflow-x: auto; }
pre code { padding: 0; background: none; }
</style>
</head>
<body>
<div class="column">
${if (photo) """<img class="top" src="$TOP_PHOTO" alt="">""" else ""}
<div class="words">
<h1>${escape(header.title.orEmpty())}</h1>
<p class="source">${escape(header.line)}</p>
<hr>
$content
</div>
</div>
</body>
</html>
""".trim()

    fun escape(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }
}
