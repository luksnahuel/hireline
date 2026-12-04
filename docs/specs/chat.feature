Feature: Chat, slice 1 (happy path)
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
      | Action     | action            |
      | Reading    | read              |
      | Sending to | send a message to |

  Scenario Outline: <Action> a conversation with a malformed id gives a 400
    When I <action> the conversation "not-a-uuid"
    Then the response is 400 Bad Request

    Examples:
      | Action     | action            |
      | Reading    | read              |
      | Sending to | send a message to |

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
