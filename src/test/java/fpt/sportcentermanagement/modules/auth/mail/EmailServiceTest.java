package fpt.sportcentermanagement.modules.auth.mail;

import fpt.sportcentermanagement.common.enums.OtpPurpose;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

class EmailServiceTest {

    @SuppressWarnings("unchecked")
    @Test
    void buildOtpHtmlEscapesRecipientNameAndIncludesCodeAndExpiry() {
        ObjectProvider<JavaMailSender> provider = Mockito.mock(ObjectProvider.class);
        EmailService service = new EmailService(provider, false, "sender@example.com", "Sports Center Management");

        String html = service.buildOtpHtml("<b>Nguyen</b>", "482910", OtpPurpose.EMAIL_VERIFICATION, 5);

        assertThat(html).contains("&lt;b&gt;Nguyen&lt;/b&gt;");
        assertThat(html).doesNotContain("<b>Nguyen</b>");
        assertThat(html).contains("482910");
        assertThat(html).contains("5 phút");
        assertThat(html).contains("SPORTS CENTER");
        assertThat(service.buildSubject(OtpPurpose.EMAIL_VERIFICATION)).contains("OTP");
        assertThat(service.buildSubject(OtpPurpose.PASSWORD_RESET)).contains("đặt lại mật khẩu");
        assertThat(service.buildSubject(OtpPurpose.LOGIN_VERIFICATION)).contains("đăng nhập");
    }

    @SuppressWarnings("unchecked")
    @Test
    void sendOtpEmailSkipsSmtpWhenDisabled() {
        ObjectProvider<JavaMailSender> provider = Mockito.mock(ObjectProvider.class);
        EmailService service = new EmailService(provider, false, "sender@example.com", "Sports Center Management");

        service.sendOtpEmail("user@example.com", "User", "123456", OtpPurpose.EMAIL_VERIFICATION, 5);

        verifyNoInteractions(provider);
    }
}
