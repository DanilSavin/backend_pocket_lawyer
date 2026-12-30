package ru.pocketlawyer.service;

public class GigaChatException extends RuntimeException {
    public static final String USER_MESSAGE = "Не удалось проверить договор через GigaChat. Попробуйте ещё раз позже.";

    public GigaChatException(String message) { super(message); }
    public GigaChatException(String message, Throwable cause) { super(message, cause); }
}
