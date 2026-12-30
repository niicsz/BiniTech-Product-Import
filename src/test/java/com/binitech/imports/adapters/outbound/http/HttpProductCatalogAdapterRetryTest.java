package com.binitech.imports.adapters.outbound.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.binitech.imports.domain.ImportConfiguration;
import com.binitech.imports.domain.ImportMode;
import com.binitech.imports.domain.ImportRow;
import com.binitech.imports.domain.SessionIdentity;
import com.binitech.imports.domain.StockMode;
import com.binitech.imports.domain.exception.ExternalServiceUnavailableException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class HttpProductCatalogAdapterRetryTest {
  private static final String APPLY = "http://pdv/api/internal/product-import/apply";
  private static final String AUTHORIZE = "http://pdv/api/internal/product-import/authorize";
  private static final SessionIdentity IDENTITY =
      new SessionIdentity("u1", "teste", "TENANT_ADMIN", "t1");

  private MockRestServiceServer server;
  private HttpProductCatalogAdapter adapter;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://pdv");
    server = MockRestServiceServer.bindTo(builder).build();
    adapter = new HttpProductCatalogAdapter(builder.build(), "chave", retry(1), retry(3));
  }

  @Test
  @DisplayName("O lote espera o PDV voltar em vez de falhar a importação")
  void batchWaitsForPdv() {
    server
        .expect(ExpectedCount.times(3), requestTo(APPLY))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
    server
        .expect(requestTo(APPLY))
        .andRespond(
            withSuccess(
                "{\"results\":[{\"lineNumber\":1,\"action\":\"CREATED\",\"productId\":\"p1\"}]}",
                MediaType.APPLICATION_JSON));

    var results = adapter.apply("job", List.of(new ImportRow()), configuration(), IDENTITY);

    assertThat(results).singleElement().satisfies(r -> assertThat(r.productId()).isEqualTo("p1"));
    server.verify();
  }

  @Test
  @DisplayName("Erro interno do PDV não repete o lote")
  void batchIsNotRepeatedOnInternalError() {
    server.expect(requestTo(APPLY)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
    List<ImportRow> rows = List.of(new ImportRow());
    ImportConfiguration configuration = configuration();

    assertThatThrownBy(() -> adapter.apply("job", rows, configuration, IDENTITY))
        .isInstanceOf(ExternalServiceUnavailableException.class);
    server.verify();
  }

  @Test
  @DisplayName("Pedido da tela tenta poucas vezes e responde indisponível")
  void screenRequestGivesUpQuickly() {
    server
        .expect(ExpectedCount.twice(), requestTo(AUTHORIZE))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

    assertThatThrownBy(() -> adapter.assertAuthorized(IDENTITY))
        .isInstanceOf(ExternalServiceUnavailableException.class);
    server.verify();
  }

  private static UnreachableServiceRetry retry(int attempts) {
    return new UnreachableServiceRetry(
        "PDV", java.util.Collections.nCopies(attempts, Duration.ofMillis(1)), duration -> {});
  }

  private static ImportConfiguration configuration() {
    return new ImportConfiguration(ImportMode.CREATE_AND_UPDATE, StockMode.IGNORE, Set.of());
  }
}
