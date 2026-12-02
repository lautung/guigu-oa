package com.lautung.lingshu.oa.process.attachment;

import java.util.List;

public record ProcessAttachmentList(List<AttachmentView> attachments, boolean canUpload) {
}
