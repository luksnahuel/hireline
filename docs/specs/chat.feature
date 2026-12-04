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
