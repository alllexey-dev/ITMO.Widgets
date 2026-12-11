package dev.alllexey.itmowidgets.feature.web.domain

/**
 * A file a page of the browser offers for download, as the platform's web view names it: the address, the browser's
 * user agent, and the `Content-Disposition` and type the site sent, when it sent them.
 */
data class WebDownload(val url: String, val userAgent: String?, val contentDisposition: String?, val mimeType: String?)
