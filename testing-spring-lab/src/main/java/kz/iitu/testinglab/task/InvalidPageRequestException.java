package kz.iitu.testinglab.task;

/** Invalid page, size, sort field or direction; the web layer maps it to 400. */
public class InvalidPageRequestException extends IllegalArgumentException {

    public InvalidPageRequestException(String message) {
        super(message);
    }
}
