package com.myboxydev.dev.exception;

import com.myboxydev.dev.dto.UserSignupRequestDTO;
import com.myboxydev.dev.dto.response.ApiErrorResponseDTO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.OffsetDateTime;
import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ApiErrorResponseDTO> handleResourceNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
      HttpStatus.NOT_FOUND.value(),
      "Not Found",
      ex.getMessage(),
      request.getRequestURI(),
      OffsetDateTime.now(),
      null
    );
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
  }

  @ExceptionHandler(FieldConflictException.class)
  public ResponseEntity<ApiErrorResponseDTO> handleFieldConflict(FieldConflictException ex, HttpServletRequest request) {
    // O campo vai em fieldErrors para o app marcar o campo certo do formulário
    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
      HttpStatus.CONFLICT.value(),
      "Conflict / Business Rule Violation",
      ex.getMessage(),
      request.getRequestURI(),
      OffsetDateTime.now(),
      List.of(new ApiErrorResponseDTO.FieldErrorDTO(ex.getField(), ex.getMessage()))
    );
    return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
  }

  @ExceptionHandler(FieldValidationException.class)
  public ResponseEntity<ApiErrorResponseDTO> handleFieldValidation(FieldValidationException ex, HttpServletRequest request) {
    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
      HttpStatus.BAD_REQUEST.value(),
      "Validation Error",
      ex.getMessage(),
      request.getRequestURI(),
      OffsetDateTime.now(),
      List.of(new ApiErrorResponseDTO.FieldErrorDTO(ex.getField(), ex.getMessage()))
    );
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
  }

  @ExceptionHandler(BusinessRuleException.class)
  public ResponseEntity<ApiErrorResponseDTO> handleBusinessRule(RuntimeException ex, HttpServletRequest request) {
    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
      HttpStatus.CONFLICT.value(),
      "Conflict / Business Rule Violation",
      ex.getMessage(),
      request.getRequestURI(),
      OffsetDateTime.now(),
      null
    );
    return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiErrorResponseDTO> handleValidationErrors(MethodArgumentNotValidException ex, HttpServletRequest request) {
    // O contrato de cadastro do app é snake_case; os erros de campo seguem o mesmo padrão
    boolean snakeCase = ex.getTarget() instanceof UserSignupRequestDTO;
    List<ApiErrorResponseDTO.FieldErrorDTO> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
            .map(err -> new ApiErrorResponseDTO.FieldErrorDTO(
                    snakeCase ? toSnakeCase(err.getField()) : err.getField(),
                    err.getDefaultMessage()))
            .toList();

    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
      HttpStatus.BAD_REQUEST.value(),
      "Validation Error",
      "Um ou mais campos do formulário contêm erros",
      request.getRequestURI(),
      OffsetDateTime.now(),
      fieldErrors
    );
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<ApiErrorResponseDTO> handleResponseStatusException(
          ResponseStatusException ex,
          HttpServletRequest request
  ) {
    HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
            status.value(),
            status.getReasonPhrase(),
            ex.getReason(),
            request.getRequestURI(),
            OffsetDateTime.now(),
            null
    );
    // Repassa headers da exceção (ex.: Retry-After de um 429 do Supabase)
    return ResponseEntity.status(status).headers(ex.getHeaders()).body(error);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiErrorResponseDTO> handleUnreadableBody(HttpMessageNotReadableException ex, HttpServletRequest request) {
    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
      HttpStatus.BAD_REQUEST.value(),
      "Bad Request",
      "Corpo da requisição inválido ou mal formatado",
      request.getRequestURI(),
      OffsetDateTime.now(),
      null
    );
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
  }

  @ExceptionHandler({MaxUploadSizeExceededException.class, MissingServletRequestPartException.class, MultipartException.class})
  public ResponseEntity<ApiErrorResponseDTO> handleBadUpload(Exception ex, HttpServletRequest request) {
    String message = ex instanceof MaxUploadSizeExceededException
            ? "A imagem pode ter até 5 MB" : "Envie a imagem no campo file";
    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
      HttpStatus.BAD_REQUEST.value(),
      "Validation Error",
      message,
      request.getRequestURI(),
      OffsetDateTime.now(),
      List.of(new ApiErrorResponseDTO.FieldErrorDTO("file", message))
    );
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ApiErrorResponseDTO> handleNoResource(NoResourceFoundException ex, HttpServletRequest request) {
    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
      HttpStatus.NOT_FOUND.value(),
      "Not Found",
      "Rota não encontrada",
      request.getRequestURI(),
      OffsetDateTime.now(),
      null
    );
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiErrorResponseDTO> handleGenericException(Exception ex, HttpServletRequest request) {
    log.error("Erro não tratado em {} {}", request.getMethod(), request.getRequestURI(), ex);
    ApiErrorResponseDTO error = new ApiErrorResponseDTO(
      HttpStatus.INTERNAL_SERVER_ERROR.value(),
      "Internal Server Error",
      "Ocorreu um erro interno no servidor. Tente novamente mais tarde.",
      request.getRequestURI(),
      OffsetDateTime.now(),
      null
    );
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
  }

  private String toSnakeCase(String field) {
    return field.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase();
  }
}
