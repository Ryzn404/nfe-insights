package com.nfeinsights.sample;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.stereotype.Component;

/**
 * ZIP para testar o arrastar e soltar: 40 notas novas (série 2, outra semente), 2 repetidas em outra pasta e 3
 * inválidas, para o relatório mostrar as três situações.
 */
@Component
class DemoZipBuilder {

    static final int NEW_NOTES = 40;
    private static final DateTimeFormatter FOLDER = DateTimeFormatter.ofPattern("yyyy-MM");

    private final SampleDataGenerator generator;
    private final NfeXmlWriter writer;

    DemoZipBuilder(SampleDataGenerator generator, NfeXmlWriter writer) {
        this.generator = generator;
        this.writer = writer;
    }

    byte[] build(LocalDate endDate) {
        List<SampleNfe> notes = generator.generate(7, NEW_NOTES + 1, endDate, 2);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (SampleNfe note : notes.subList(0, NEW_NOTES)) {
                add(zip, "notas/" + note.issuedAt().format(FOLDER) + "/" + fileName(note), writer.write(note));
            }
            for (SampleNfe note : notes.subList(0, 2)) {
                add(zip, "repetidas/" + fileName(note), writer.write(note));
            }
            SampleNfe base = notes.get(NEW_NOTES);
            String xml = new String(writer.write(base), StandardCharsets.UTF_8);
            String key = base.accessKey();
            String wrongKey = key.substring(0, 43) + (char) ('0' + (key.charAt(43) - '0' + 1) % 10);
            add(zip, "invalidas/chave-com-dv-errado.xml", bytes(xml.replace(key, wrongKey)));
            add(zip, "invalidas/xml-quebrado.xml", bytes(xml.substring(0, xml.length() / 2)));
            add(zip, "invalidas/nfce-modelo-65.xml", bytes(xml.replace("<mod>55</mod>", "<mod>65</mod>")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    static String fileName(SampleNfe note) {
        return note.accessKey() + "-nfe.xml";
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static void add(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }
}
