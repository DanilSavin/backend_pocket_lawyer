package ru.pocketlawyer.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocumentReviewsTest {
    private final LocalRedactor redactor = mock(LocalRedactor.class);
    private final Clock clock = mock(Clock.class);
    private final DocumentReviews reviews = new DocumentReviews(new DocumentValidator(),new DocumentTextExtractor(),redactor,clock);
    private final MockMultipartFile file = new MockMultipartFile("file","private.txt",null,"Договор".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    @Test void discardsAndExpiresWithoutMixingChats() {
        var now = Instant.now();
        when(clock.instant()).thenReturn(now);
        when(redactor.redact("Договор")).thenReturn(new LocalRedactor.Result("Договор",Map.of()));
        var web = reviews.prepare(file,null);
        var bot = reviews.prepare(file,123L);
        var request = new DocumentReviews.Confirmation(bot.id(), true, List.of());
        assertThrows(DocumentValidationException.class, () -> reviews.confirm(request,null));
        assertThrows(DocumentValidationException.class, () -> reviews.confirm(request,456L));
        reviews.discard(web.id());
        assertThrows(DocumentValidationException.class, () -> reviews.confirm(new DocumentReviews.Confirmation(web.id(),true,List.of()),null));
        assertEquals(bot,reviews.telegram(123L));
        when(clock.instant()).thenReturn(now.plusSeconds(900));
        assertThrows(DocumentValidationException.class, () -> reviews.confirm(request,123L));
    }

    @Test void neverFallsBackToOriginalOnFailure() {
        var bad = new MockMultipartFile("file","scan.pdf",null,new byte[]{1,2,3});
        assertThrows(DocumentValidationException.class, () -> reviews.prepare(bad,null));
        verifyNoInteractions(redactor);
        when(redactor.redact(anyString())).thenThrow(new DocumentValidationException("offline"));
        assertThrows(DocumentValidationException.class, () -> reviews.prepare(file,null));
    }

    @Test void rejectsLongTextWithoutSendingATruncatedCopy() {
        var large = new MockMultipartFile("file", "large.txt", "text/plain",
                "a".repeat(1_000_001).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var error = assertThrows(DocumentValidationException.class, () -> reviews.prepare(large, null));
        assertTrue(error.getMessage().contains("1 000 000"));
        verifyNoInteractions(redactor);
    }

    @Test void rejectInvalidMaskOrEmptyResult() {
        when(clock.instant()).thenReturn(Instant.now());
        when(redactor.redact("Договор")).thenReturn(new LocalRedactor.Result("Договор",Map.of()));
        for (int end : List.of(7, 42)) {
            var id = reviews.prepare(file,null).id();
            var req = new DocumentReviews.Confirmation(id,true,List.of(new DocumentReviews.Mask(0,end,false)));
            assertThrows(DocumentValidationException.class, () -> reviews.confirm(req,null));
        }
    }
}
