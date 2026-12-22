package com.kuronami.mdmvista.client.media;

import java.io.IOException;

/** Raised when an external tool download is attempted without recorded user approval. */
public class DownloadConsentRequiredException extends IOException {
    public DownloadConsentRequiredException(String message) {
        super(message);
    }
}
