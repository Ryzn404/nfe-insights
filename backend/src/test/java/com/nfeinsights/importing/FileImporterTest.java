package com.nfeinsights.importing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FileImporterTest {

    @Test
    void truncateKeepsTextThatFits() {
        assertThat(FileImporter.truncate("abcd", 4)).isEqualTo("abcd");
        assertThat(FileImporter.truncate(null, 4)).isNull();
    }

    @Test
    void truncateNeverSplitsAnEmoji() {
        assertThat(FileImporter.truncate("a😀😀", 4)).isEqualTo("a😀…");
        assertThat(FileImporter.truncate("ab😀😀", 4))
                .as("meio emoji não vira JSON válido")
                .isEqualTo("ab…");
    }
}
