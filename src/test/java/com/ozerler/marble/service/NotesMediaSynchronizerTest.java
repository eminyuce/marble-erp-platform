package com.ozerler.marble.service;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotesMediaSynchronizerTest {

    @Mock
    private MediaAssociationService mediaAssociationService;

    @InjectMocks
    private NotesMediaSynchronizer notesMediaSynchronizer;

    @Test
    @DisplayName("Notes and sale notes on any saved record are linked to their images")
    void syncsEveryNotesField() {
        SampleDocument document = new SampleDocument();
        document.id = 4L;
        document.notes = "<img src=\"/api/v1/media/9/content\">";
        document.saleNotes = "";

        notesMediaSynchronizer.sync(document);

        Mockito.verify(mediaAssociationService).sync(
                "SAMPLE_DOCUMENT", 4L, "NOTES", "<img src=\"/api/v1/media/9/content\">");
        Mockito.verify(mediaAssociationService).sync("SAMPLE_DOCUMENT", 4L, "SALE_NOTES", "");
    }

    @Test
    @DisplayName("Field names become the association codes used by block and project saves")
    void codesMatchExistingSaves() {
        Assertions.assertEquals("BLOCK", NotesMediaSynchronizer.code("Block"));
        Assertions.assertEquals("SALE_NOTES", NotesMediaSynchronizer.code("saleNotes"));
        Assertions.assertEquals("PROJECT", NotesMediaSynchronizer.code("Project"));
    }

    static class SampleDocument {
        private Long id;
        private String notes;
        private String saleNotes;

        public Long getId() {
            return id;
        }

        public String getNotes() {
            return notes;
        }

        public String getSaleNotes() {
            return saleNotes;
        }
    }
}
