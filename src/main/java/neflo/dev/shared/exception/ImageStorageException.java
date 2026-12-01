package neflo.dev.shared.exception;

public class ImageStorageException extends CustomRuntimeException {

    public ImageStorageException(String errorCode, String message) {
        super(errorCode, message);
    }

    public ImageStorageException(String errorCode, String message, Throwable e) {
        super(errorCode, message, e);
    }

}
