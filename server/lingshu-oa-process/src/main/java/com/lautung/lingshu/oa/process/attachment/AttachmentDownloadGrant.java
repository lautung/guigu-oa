package com.lautung.lingshu.oa.process.attachment;

import java.util.Date;

public record AttachmentDownloadGrant(String downloadUrl, Date expiresAt) {
}
