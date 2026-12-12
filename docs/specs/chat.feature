Feature: Chat
  A conversation holds the messages between the user and the assistant.
  The assistant's answer comes from the LLM provider and streams back token by token.

  Scenario: Starting a conversation creates it with no messages
    When I start a conversation
    Then the conversation exists
    And it has no messages

  Scenario: Sending a message streams the answer back token by token, and stores both messages
    Given a conversation
    And the provider will answer with the tokens "Hello", " there", "!"
    When I send the message "Hi"
    Then I receive the tokens "Hello", " there", "!" one at a time
    And then a done event carrying the id of the stored answer
    And the conversation holds, in order:
      | role      | text         |
      | user      | Hi           |
      | assistant | Hello there! |

  Scenario: Reading a conversation returns its messages in order, with their roles
    Given a conversation where I sent "Hi" and the assistant answered "Hello!"
    And then I sent "How are you?" and the assistant answered "Fine, thanks."
    When I read the conversation
    Then I get its messages, in order:
      | role      | text          |
      | user      | Hi            |
      | assistant | Hello!        |
      | user      | How are you?  |
      | assistant | Fine, thanks. |

  Scenario: The second message in a conversation sends the full history to the provider
    Given a conversation where I sent "Hi" and the assistant answered "Hello!"
    When I send the message "How are you?"
    Then the provider receives this history, in order:
      | role      | content      |
      | user      | Hi           |
      | assistant | Hello!       |
      | user      | How are you? |

  Scenario Outline: <Action> a conversation that doesn't exist gives a 404
    Given no conversation exists with the id I use
    When I <action> it
    Then the response is 404 Not Found

    Examples:
      | Action       | action            |
      | Reading      | read              |
      | Sending to   | send a message to |
      | Regenerating | regenerate        |

  Scenario Outline: <Action> a conversation with a malformed id gives a 400
    When I <action> the conversation "not-a-uuid"
    Then the response is 400 Bad Request

    Examples:
      | Action       | action            |
      | Reading      | read              |
      | Sending to   | send a message to |
      | Regenerating | regenerate        |

  Scenario: Sending a blank message gives a 400, and nothing is stored or sent
    Given a conversation
    When I send the message "   "
    Then the response is 400 Bad Request
    And the conversation has no messages
    And the provider receives nothing

  Scenario: Sending a body that doesn't parse gives a 400
    Given a conversation
    When I send a message whose body isn't valid JSON
    Then the response is 400 Bad Request

  Scenario: Sending without accepting an event stream gives a 406, and nothing is stored or sent
    Given a conversation
    When I send the message "Hi" without accepting an event stream
    Then the response is 406 Not Acceptable
    And the conversation has no messages
    And the provider receives nothing

  Scenario Outline: A transient provider failure (<failure>) retries before the first token and succeeds
    Given a conversation
    And the provider fails twice with <failure>, then answers with "Hello!"
    When I send the message "Hi"
    Then I receive the token "Hello!" and a done event
    And the conversation holds, in order:
      | role      | text   |
      | user      | Hi     |
      | assistant | Hello! |

    Examples:
      | failure            |
      | 503 error          |
      | 429 rate limit     |
      | first-byte timeout |

  Scenario Outline: Three consecutive <failure> responses give <status>, and keep the user message
    Given a conversation
    And the provider fails three times with <failure>, then would answer with "Hello!"
    When I send the message "Hi"
    Then the response is <status> with error <error>
    And the conversation holds, in order:
      | role | text |
      | user | Hi   |

    Examples:
      | failure            | status                  | error               |
      | 503 error          | 502 Bad Gateway         | LlmProviderError    |
      | 429 rate limit     | 503 Service Unavailable | LlmRateLimitedError |
      | first-byte timeout | 504 Gateway Timeout     | LlmTimeoutError     |

  Scenario Outline: A non-retryable provider failure (<failure>) fails immediately with 502, and keeps the user message
    Given a conversation
    And the provider fails once with <failure> containing internal details, then would answer with "Hello!"
    When I send the message "Hi"
    Then the response is 502 Bad Gateway with error LlmProviderError
    And the response does not leak the provider's raw error body or API key
    And the conversation holds, in order:
      | role | text |
      | user | Hi   |

    Examples:
      | failure                               |
      | 400 Bad Request                       |
      | 401 Unauthorized                      |
      | 429 with insufficient_quota           |
      | 429 with credit_balance_exhausted     |
      | 429 with monthly_spend_limit_exceeded |

  Scenario: A provider dropping the stream mid-answer sends an error event, does not retry, and discards the partial answer
    Given a conversation
    And the provider streams "Hello" and closes without finishing, then would answer with "Hello again!"
    When I send the message "Hi"
    Then I receive the token "Hello", followed by an error event for LlmIncompleteAnswerError, and no done event
    And the conversation holds, in order:
      | role | text |
      | user | Hi   |

  Scenario: An empty provider answer sends an error event, does not retry, and stores no assistant message
    Given a conversation
    And the provider finishes without any content, then would answer with "Hello again!"
    When I send the message "Hi"
    Then I receive an error event for LlmIncompleteAnswerError and no done event
    And the conversation holds, in order:
      | role | text |
      | user | Hi   |

  Scenario: Disconnecting mid-stream aborts the provider call and stores no partial answer
    Given a conversation
    And the provider streams "Hello" and then pauses
    When I send the message "Hi", read "Hello", and close the connection
    Then the provider stream is aborted
    And the conversation holds, in order:
      | role | text |
      | user | Hi   |

  Scenario: Sending a second message after a failed turn sends both user messages in order and stores one answer
    Given a conversation where I sent "I'm hiring a backend engineer." and the provider failed
    And the provider will answer with "Here is a Kotlin and Postgres role description."
    When I send the message "Focus on Kotlin and Postgres."
    Then the provider receives this history, in order:
      | role | content                        |
      | user | I'm hiring a backend engineer. |
      | user | Focus on Kotlin and Postgres.  |
    And I receive the token "Here is a Kotlin and Postgres role description." and a done event
    And the conversation holds, in order:
      | role      | text                                          |
      | user      | I'm hiring a backend engineer.                |
      | user      | Focus on Kotlin and Postgres.                 |
      | assistant | Here is a Kotlin and Postgres role description. |

  Scenario: Regenerating after an assistant answer replaces it with a fresh answer
    Given a conversation where I sent "Hi" and the assistant answered "Hello!"
    And then I sent "Give me a short tagline for a hiring app" and the assistant answered "Hire faster."
    And the provider will answer with the tokens "Better hires, ", "less noise."
    When I regenerate the conversation
    Then the provider receives this history, in order:
      | role      | content                                  |
      | user      | Hi                                       |
      | assistant | Hello!                                   |
      | user      | Give me a short tagline for a hiring app |
    And I receive the tokens "Better hires, ", "less noise." one at a time
    And then a done event carrying the id of the stored replacement
    And the conversation holds, in order:
      | role      | text                                     |
      | user      | Hi                                       |
      | assistant | Hello!                                   |
      | user      | Give me a short tagline for a hiring app |
      | assistant | Better hires, less noise.                |
    And the last message has a new id

  Scenario: Regenerating after an unanswered user message generates and stores the assistant answer
    Given a conversation where I sent "Give me a short tagline for a hiring app" and the provider failed
    And the provider will answer with "Better hires, less noise."
    When I regenerate the conversation
    Then the provider receives this history, in order:
      | role | content                                  |
      | user | Give me a short tagline for a hiring app |
    And I receive the token "Better hires, less noise." and a done event carrying the id of the stored answer
    And the conversation holds, in order:
      | role      | text                                     |
      | user      | Give me a short tagline for a hiring app |
      | assistant | Better hires, less noise.                |

  Scenario: Regenerating when the provider fails before the first token leaves the previous answer intact
    Given a conversation where I sent "Give me a short tagline for a hiring app" and the assistant answered "Hire faster."
    And the provider fails three times with 503 error
    When I regenerate the conversation
    Then the response is 502 Bad Gateway with error LlmProviderError
    And the conversation still holds "Hire faster." with its original id

  Scenario: Regenerating when the provider drops the stream mid-answer sends an error event and leaves the previous answer intact
    Given a conversation where I sent "Give me a short tagline for a hiring app" and the assistant answered "Hire faster."
    And the provider streams "Better hires" and closes without finishing
    When I regenerate the conversation
    Then I receive the token "Better hires", followed by an error event for LlmIncompleteAnswerError, and no done event
    And the conversation still holds "Hire faster." with its original id

  Scenario: Disconnecting mid-stream while regenerating aborts the provider call and leaves the previous answer intact
    Given a conversation where I sent "Give me a short tagline for a hiring app" and the assistant answered "Hire faster."
    And the provider streams "Better hires" and then pauses
    When I regenerate the conversation, read "Better hires", and close the connection
    Then the provider stream is aborted
    And the conversation still holds "Hire faster." with its original id

  Scenario: Regenerating an empty conversation gives a 400, and the provider receives nothing
    Given a conversation
    When I regenerate the conversation
    Then the response is 400 Bad Request with error NothingToRegenerateError
    And the provider receives nothing

  Scenario: Regenerating without accepting an event stream gives a 406, and nothing is changed or sent
    Given a conversation where I sent "Give me a short tagline for a hiring app" and the assistant answered "Hire faster."
    When I regenerate the conversation without accepting an event stream
    Then the response is 406 Not Acceptable
    And the conversation still holds "Hire faster." with its original id
    And the provider receives nothing
