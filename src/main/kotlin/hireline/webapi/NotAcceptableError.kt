package hireline.webapi

class NotAcceptableError(mediaType: String) :
    RuntimeException("This answer is $mediaType, and the request's Accept header doesn't take it")
