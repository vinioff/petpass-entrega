package com.petpass.api.domain.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * Erro de regra de negócio. Sai como ProblemDetail (RFC 9457), igual aos outros erros da API:
 * "detail" tem a mensagem e "code" tem o código estável (CodigoErro).
 */
public class ApiException extends ErrorResponseException {

    public ApiException(HttpStatus status, CodigoErro codigo, String mensagem) {
        super(status, detalhe(status, codigo, mensagem), null);
    }

    private static ProblemDetail detalhe(HttpStatus status, CodigoErro codigo, String mensagem) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, mensagem);
        pd.setProperty("code", codigo.name());
        return pd;
    }
}
