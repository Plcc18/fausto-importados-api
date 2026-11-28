package com.example.fausto_importados_api.service;

import com.cloudinary.Cloudinary;
import com.example.fausto_importados_api.exception.FieldValidationException;
import com.example.fausto_importados_api.services.CampaignImageService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CampaignImageServiceTest {

    /**
     * Hoje o limite de multipart recusa antes (ver UploadApiTest); o serviço continua valendo se aquele limite subir
     * por causa de outro upload.
     */
    @Test
    void theServiceRefusesALargeBannerByItself() {
        Cloudinary cloudinary = mock(Cloudinary.class);
        MultipartFile file = mock(MultipartFile.class);
        when(file.getSize()).thenReturn(CampaignImageService.MAX_BYTES + 1);

        assertThatThrownBy(() -> new CampaignImageService(cloudinary).upload(file))
                .isInstanceOfSatisfying(FieldValidationException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
                    assertThat(e.code()).isEqualTo("file_too_large");
                });
        verifyNoInteractions(cloudinary);
    }
}
