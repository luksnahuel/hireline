package hireline.webapi

class MalformedBodyError(cause: Throwable) :
    RuntimeException("The request body doesn't parse as this endpoint's JSON", cause)
