package com.flowmessage.system.pdu

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * OMA/WAP MMS Encapsulation & WSP binary header constants.
 */
object PduHeaders {
    // MMS header field tags (with 0x80 short-integer bit)
    const val BCC = 0x81
    const val CC = 0x82
    const val CONTENT_LOCATION = 0x83
    const val CONTENT_TYPE = 0x84
    const val DATE = 0x85
    const val DELIVERY_REPORT = 0x86
    const val DELIVERY_TIME = 0x87
    const val EXPIRY = 0x88
    const val FROM = 0x89
    const val MESSAGE_CLASS = 0x8A
    const val MESSAGE_ID = 0x8B
    const val MESSAGE_TYPE = 0x8C
    const val MMS_VERSION = 0x8D
    const val MESSAGE_SIZE = 0x8E
    const val PRIORITY = 0x8F
    const val READ_REPORT = 0x90
    const val REPORT_ALLOWED = 0x91
    const val RESPONSE_STATUS = 0x92
    const val RESPONSE_TEXT = 0x93
    const val SENDER_VISIBILITY = 0x94
    const val STATUS = 0x95
    const val SUBJECT = 0x96
    const val TO = 0x97
    const val TRANSACTION_ID = 0x98
    const val RETRIEVE_STATUS = 0x99
    const val RETRIEVE_TEXT = 0x9A
    const val READ_STATUS = 0x9B
    const val REPLY_CHARGING = 0x9C
    const val REPLY_CHARGING_DEADLINE = 0x9D
    const val REPLY_CHARGING_ID = 0x9E
    const val REPLY_CHARGING_SIZE = 0x9F
    const val PREVIOUSLY_SENT_BY = 0xA0
    const val PREVIOUSLY_SENT_DATE = 0xA1
    const val STORE = 0xA2
    const val MM_STATE = 0xA3
    const val MM_FLAGS = 0xA4
    const val STORE_STATUS = 0xA5
    const val STORE_STATUS_TEXT = 0xA6
    const val STORED = 0xA7
    const val ATTRIBUTES = 0xA8
    const val TOTALS = 0xA9
    const val MBOX_TOTALS = 0xAA
    const val QUOTAS = 0xAB
    const val MBOX_QUOTAS = 0xAC
    const val MESSAGE_COUNT = 0xAD
    const val CONTENT = 0xAE
    const val START = 0xAF
    const val ADDITIONAL_HEADERS = 0xB0
    const val DISTRIBUTION_INDICATOR = 0xB1
    const val ELEMENT_DESCRIPTOR = 0xB2
    const val LIMIT = 0xB3
    const val RECOMMENDED_RETRIEVAL_MODE = 0xB4
    const val RECOMMENDED_RETRIEVAL_MODE_TEXT = 0xB5
    const val STATUS_TEXT = 0xB6
    const val APPLIC_ID = 0xB7
    const val REPLY_APPLIC_ID = 0xB8
    const val AUX_APPLIC_ID = 0xB9
    const val CONTENT_CLASS = 0xBA
    const val DRM_CONTENT = 0xBB
    const val ADAPTATION_ALLOWED = 0xBC
    const val REPLACE_ID = 0xBD
    const val CANCEL_ID = 0xBE
    const val CANCEL_STATUS = 0xBF

    // Message types
    const val MESSAGE_TYPE_SEND_REQ = 0x80
    const val MESSAGE_TYPE_SEND_CONF = 0x81
    const val MESSAGE_TYPE_NOTIFICATION_IND = 0x82
    const val MESSAGE_TYPE_NOTIFYRESP_IND = 0x83
    const val MESSAGE_TYPE_RETRIEVE_CONF = 0x84
    const val MESSAGE_TYPE_ACKNOWLEDGE_IND = 0x85
    const val MESSAGE_TYPE_DELIVERY_IND = 0x86
    const val MESSAGE_TYPE_READ_REC_IND = 0x87
    const val MESSAGE_TYPE_READ_ORIG_IND = 0x88

    // MMS Versions
    const val MMS_VERSION_1_0 = 0x90
    const val MMS_VERSION_1_1 = 0x91
    const val MMS_VERSION_1_2 = 0x92
    const val MMS_VERSION_1_3 = 0x93

    // Boolean / Option Values
    const val VALUE_YES = 0x80
    const val VALUE_NO = 0x81
    const val VALUE_ABSOLUTE_TOKEN = 0x80
    const val VALUE_RELATIVE_TOKEN = 0x81

    // From field tokens
    const val FROM_ADDRESS_PRESENT_TOKEN = 0x80
    const val FROM_INSERT_ADDRESS_TOKEN = 0x81

    // Message class tokens
    const val MESSAGE_CLASS_PERSONAL = 0x80
    const val MESSAGE_CLASS_ADVERTISEMENT = 0x81
    const val MESSAGE_CLASS_INFORMATIONAL = 0x82
    const val MESSAGE_CLASS_AUTO = 0x83

    // Priority tokens
    const val PRIORITY_LOW = 0x80
    const val PRIORITY_NORMAL = 0x81
    const val PRIORITY_HIGH = 0x82

    // Response / Retrieve Status
    const val RESPONSE_STATUS_OK = 0x80
    const val RETRIEVE_STATUS_OK = 0x80

    // WSP Multipart Part Header field numbers (short-integer = field | 0x80)
    const val PART_HEADER_CONTENT_LOCATION = 0x8E // 0x0E | 0x80
    const val PART_HEADER_CONTENT_TYPE = 0x91     // 0x11 | 0x80
    const val PART_HEADER_CONTENT_DISPOSITION = 0xAE // 0x2E | 0x80
    const val PART_HEADER_CONTENT_ID = 0xC0       // 0x40 | 0x80

    // WSP Content-Type parameter well-known numbers (short-integer = param | 0x80)
    const val PARAM_Q = 0x80
    const val PARAM_CHARSET = 0x81
    const val PARAM_LEVEL = 0x82
    const val PARAM_TYPE = 0x83
    const val PARAM_NAME = 0x85
    const val PARAM_FILENAME = 0x86
    const val PARAM_DIFFERENCES = 0x87
    const val PARAM_PADDING = 0x88
    const val PARAM_TYPE_REL = 0x89
    const val PARAM_START = 0x8A
    const val PARAM_START_INFO = 0x8B
    const val PARAM_NAME_V14 = 0x97
    const val PARAM_FILENAME_V14 = 0x98

    // Address types for Android Telephony content://mms/<id>/addr
    const val ADDR_TYPE_BCC = 129
    const val ADDR_TYPE_CC = 130
    const val ADDR_TYPE_FROM = 137
    const val ADDR_TYPE_TO = 151

    // Character set MIBEnum constants
    const val CHARSET_ANY = 0
    const val CHARSET_US_ASCII = 3
    const val CHARSET_ISO_8859_1 = 4
    const val CHARSET_UTF_8 = 106
    const val CHARSET_UTF_16 = 1015
    const val CHARSET_UTF_16BE = 1013
    const val CHARSET_UTF_16LE = 1014

    fun charsetForMib(mibEnum: Int): Charset = when (mibEnum) {
        CHARSET_US_ASCII -> StandardCharsets.US_ASCII
        CHARSET_ISO_8859_1 -> StandardCharsets.ISO_8859_1
        CHARSET_UTF_16 -> StandardCharsets.UTF_16
        CHARSET_UTF_16BE -> StandardCharsets.UTF_16BE
        CHARSET_UTF_16LE -> StandardCharsets.UTF_16LE
        CHARSET_UTF_8, CHARSET_ANY -> StandardCharsets.UTF_8
        else -> StandardCharsets.UTF_8
    }

    // WSP Well-Known Content Types (WAP-230-WSP Table 40)
    val WELL_KNOWN_CONTENT_TYPES: Array<String> = arrayOf(
        "*/*",                                          // 0x00
        "text/*",                                       // 0x01
        "text/html",                                    // 0x02
        "text/plain",                                   // 0x03
        "text/x-hdml",                                  // 0x04
        "text/x-ttml",                                  // 0x05
        "text/x-vCalendar",                             // 0x06
        "text/x-vCard",                                 // 0x07
        "text/vnd.wap.wml",                             // 0x08
        "text/vnd.wap.wmlscript",                       // 0x09
        "text/vnd.wap.wta-event",                       // 0x0A
        "multipart/*",                                  // 0x0B
        "multipart/mixed",                              // 0x0C
        "multipart/form-data",                          // 0x0D
        "multipart/byteranges",                         // 0x0E
        "multipart/alternative",                        // 0x0F
        "application/*",                                // 0x10
        "application/java-vm",                          // 0x11
        "application/x-www-form-urlencoded",            // 0x12
        "application/x-hdmlc",                          // 0x13
        "application/vnd.wap.wmlc",                     // 0x14
        "application/vnd.wap.wmlscriptc",               // 0x15
        "application/vnd.wap.wta-eventc",               // 0x16
        "application/vnd.wap.uaprof",                   // 0x17
        "application/vnd.wap.wtls-ca-certificate",      // 0x18
        "application/vnd.wap.wtls-user-certificate",    // 0x19
        "application/x-x509-ca-cert",                   // 0x1A
        "application/x-x509-user-cert",                 // 0x1B
        "image/*",                                      // 0x1C
        "image/gif",                                    // 0x1D
        "image/jpeg",                                   // 0x1E
        "image/tiff",                                   // 0x1F
        "image/png",                                    // 0x20
        "image/vnd.wap.wbmp",                           // 0x21
        "application/vnd.wap.multipart.*",              // 0x22
        "application/vnd.wap.multipart.mixed",          // 0x23
        "application/vnd.wap.multipart.form-data",      // 0x24
        "application/vnd.wap.multipart.byteranges",     // 0x25
        "application/vnd.wap.multipart.alternative",    // 0x26
        "application/xml",                              // 0x27
        "text/xml",                                     // 0x28
        "application/vnd.wap.wbxml",                    // 0x29
        "application/x-x968-cross-cert",                // 0x2A
        "application/x-x968-ca-cert",                   // 0x2B
        "application/x-x968-user-cert",                 // 0x2C
        "text/vnd.wap.si",                              // 0x2D
        "application/vnd.wap.sic",                      // 0x2E
        "text/vnd.wap.sl",                              // 0x2F
        "application/vnd.wap.slc",                      // 0x30
        "text/vnd.wap.co",                              // 0x31
        "application/vnd.wap.coc",                      // 0x32
        "application/vnd.wap.multipart.related",        // 0x33
        "application/vnd.wap.sia",                      // 0x34
        "text/vnd.wap.connectivity-xml",                // 0x35
        "application/vnd.wap.connectivity-wbxml",       // 0x36
        "application/pkcs7-mime",                       // 0x37
        "application/vnd.wap.hashed-certificate",       // 0x38
        "application/vnd.wap.signed-certificate",       // 0x39
        "application/vnd.wap.cert-response",            // 0x3A
        "application/xhtml+xml",                        // 0x3B
        "application/wml+xml",                          // 0x3C
        "text/css",                                     // 0x3D
        "application/vnd.wap.mms-message",              // 0x3E
        "application/vnd.wap.rollover-certificate",     // 0x3F
        "application/vnd.wap.locc+wbxml",               // 0x40
        "application/vnd.wap.loc+xml",                  // 0x41
        "application/vnd.syncml.dm+wbxml",              // 0x42
        "application/vnd.syncml.dm+xml",                // 0x43
        "application/vnd.syncml.notification",          // 0x44
        "application/vnd.wap.xhtml+xml",                // 0x45
        "application/vnd.wv.csp.cir",                   // 0x46
        "application/vnd.oma.dd+xml",                   // 0x47
        "application/vnd.oma.drm.message",              // 0x48
        "application/vnd.oma.drm.content",              // 0x49
        "application/vnd.oma.drm.rights+xml",           // 0x4A
        "application/vnd.oma.drm.rights+wbxml",         // 0x4B
        "application/vnd.oma.drm.dcf",                  // 0x4C
        "application/vnd.oma.drm.reconnect+xml",        // 0x4D
        "application/vnd.oma.drm.rights+xml"            // 0x4E
    )

    private val CONTENT_TYPE_TO_CODE: Map<String, Int> = buildMap {
        for (i in WELL_KNOWN_CONTENT_TYPES.indices) {
            put(WELL_KNOWN_CONTENT_TYPES[i].lowercase(), i)
        }
    }

    fun wellKnownContentTypeForCode(code: Int): String? =
        if (code in WELL_KNOWN_CONTENT_TYPES.indices) WELL_KNOWN_CONTENT_TYPES[code] else null

    fun codeForContentType(mimeType: String): Int? =
        CONTENT_TYPE_TO_CODE[mimeType.trim().lowercase()]

    fun normalizeAddress(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim()
            .substringBefore("/TYPE=")
            .trim()
    }
}
