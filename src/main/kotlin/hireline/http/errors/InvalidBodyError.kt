package hireline.http.errors

class InvalidBodyError(cause: Throwable) :
    RuntimeException("The request body doesn't parse as this endpoint's JSON", cause)
