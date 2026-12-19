package com.nfeinsights.importing;

public record ImportFileResponse(
        int index, String fileName, FileOutcome outcome, String message, String accessKey, Long invoiceId) {

    static ImportFileResponse from(ImportFileResult result) {
        return new ImportFileResponse(
                result.getFileIndex(),
                result.getFileName(),
                result.getOutcome(),
                result.getMessage(),
                result.getAccessKey(),
                result.getInvoiceId());
    }
}
