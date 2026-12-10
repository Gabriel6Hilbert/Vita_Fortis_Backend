package VitaFortis.demo.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import jakarta.servlet.http.HttpServletRequest;
import VitaFortis.demo.v1.service.RecuperacaoSenhaService.EmailIndisponivelException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    ResponseEntity<Map<String, Object>> credenciaisInvalidas(org.springframework.security.core.AuthenticationException ex) {
        return resposta(HttpStatus.UNAUTHORIZED, "E-mail ou senha inválidos.", null);
    }

    @ExceptionHandler({org.springframework.dao.OptimisticLockingFailureException.class,
            org.springframework.dao.PessimisticLockingFailureException.class})
    ResponseEntity<Map<String, Object>> concorrencia(RuntimeException ex) {
        return resposta(HttpStatus.CONFLICT, "A sacola ou o produto foi atualizado em outra operação. Atualize os dados e tente novamente.", null);
    }

    @ExceptionHandler(EmailIndisponivelException.class)
    ResponseEntity<Map<String, Object>> emailIndisponivel(EmailIndisponivelException ex) {
        return resposta(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), null);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, Object>> arquivoGrande(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        String mensagem = request.getRequestURI().endsWith("/imagens")
                ? "A imagem deve ter no máximo 5 MB"
                : "O arquivo excede o limite de upload do servidor. Confira o limite indicado no editor.";
        return resposta(HttpStatus.PAYLOAD_TOO_LARGE, mensagem, null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, Object>> regra(IllegalArgumentException ex) {
        return resposta(HttpStatus.BAD_REQUEST, ex.getMessage(), null);
    }

    @ExceptionHandler(RevisaoDivergenteException.class)
    ResponseEntity<Map<String, Object>> revisaoDivergente(RevisaoDivergenteException ex) {
        return resposta(HttpStatus.CONFLICT, ex.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> validacao(MethodArgumentNotValidException ex) {
        Map<String, String> campos = new LinkedHashMap<>();
        for (FieldError erro : ex.getBindingResult().getFieldErrors()) campos.put(erro.getField(), erro.getDefaultMessage());
        return resposta(HttpStatus.UNPROCESSABLE_ENTITY, "Dados invalidos", campos);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Map<String, Object>> proibido(AccessDeniedException ex) {
        return resposta(HttpStatus.FORBIDDEN, ex.getMessage(), null);
    }

    private ResponseEntity<Map<String, Object>> resposta(HttpStatus status, String mensagem, Object detalhes) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", LocalDateTime.now()); body.put("status", status.value());
        body.put("erro", status.getReasonPhrase()); body.put("mensagem", mensagem);
        if (detalhes != null) body.put("detalhes", detalhes);
        return ResponseEntity.status(status).body(body);
    }
}
