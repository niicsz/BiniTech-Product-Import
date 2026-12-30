package com.binitech.imports.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.binitech.imports.application.ports.outbound.AuthenticationPort;
import com.binitech.imports.application.ports.outbound.ProductCatalogPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class HttpClientConfigurationTest {
  private final ApplicationContextRunner context =
      new ApplicationContextRunner()
          .withInitializer(new ConfigDataApplicationContextInitializer())
          .withInitializer(
              c ->
                  c.getBeanFactory()
                      .setConversionService(ApplicationConversionService.getSharedInstance()))
          .withPropertyValues(
              "auth.service-url=http://auth",
              "pdv.service-url=http://pdv",
              "pdv.service-key=" + "x".repeat(32))
          .withUserConfiguration(HttpClientConfiguration.class);

  @Test
  @DisplayName("As pausas padrão do application.yaml são lidas")
  void readsDefaultPauses() {
    context.run(
        c -> {
          assertThat(c).hasNotFailed();
          assertThat(c).hasSingleBean(AuthenticationPort.class);
          assertThat(c).hasSingleBean(ProductCatalogPort.class);
        });
  }

  @Test
  @DisplayName("Pausa inválida impede a subida")
  void rejectsInvalidPause() {
    context.withPropertyValues("pdv.batch-retry-pauses=2s,abc").run(c -> assertThat(c).hasFailed());
  }
}
