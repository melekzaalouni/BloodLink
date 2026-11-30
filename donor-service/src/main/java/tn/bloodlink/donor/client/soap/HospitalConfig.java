
package tn.bloodlink.donor.client.soap;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.transport.http.HttpUrlConnectionMessageSender;

import java.time.Duration;

@Configuration
public class HospitalConfig {

    @Bean
    public Jaxb2Marshaller hospitalMarshaller() {

        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();

        marshaller.setContextPath("tn.bloodlink.donor.soap");

        return marshaller;
    }

    @Bean
    public WebServiceTemplate hospitalWebServiceTemplate(
            Jaxb2Marshaller hospitalMarshaller) {

        WebServiceTemplate template = new WebServiceTemplate();

        template.setMarshaller(hospitalMarshaller);
        template.setUnmarshaller(hospitalMarshaller);

        HttpUrlConnectionMessageSender messageSender =
                new HttpUrlConnectionMessageSender();

        messageSender.setConnectionTimeout(Duration.ofSeconds(1));
        messageSender.setReadTimeout(Duration.ofSeconds(3));

        template.setMessageSender(messageSender);

        return template;
    }
}
