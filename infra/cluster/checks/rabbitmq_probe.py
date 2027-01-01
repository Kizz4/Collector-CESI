"""Essai de RabbitMQ avec les comptes des services, en AMQP.

Lancé par check-rabbitmq.sh, qui fournit le port et les mots de passe par l'environnement
(RABBITMQ_PORT, CATALOG_PASSWORD, MODERATION_PASSWORD) et redémarre le broker entre les phases.
Les files sont déclarées comme le font les services (RabbitMqConfiguration de moderation-service).
"""

import os
import sys
import time

import pika

EVENTS = "collector.events"
DEAD_LETTERS = "collector.dlx"
QUEUE = "moderation-service.events"
DEAD_QUEUE = QUEUE + ".dlq"
RETRY_QUEUE = QUEUE + ".retry"
ROUTING_KEY = "article.submitted"
COUNT = 20


def connect(account, password_variable):
    credentials = pika.PlainCredentials(account, os.environ[password_variable])
    parameters = pika.ConnectionParameters("127.0.0.1", int(os.environ["RABBITMQ_PORT"]), "/", credentials)
    return pika.BlockingConnection(parameters)


def catalog():
    return connect("catalog-service", "CATALOG_PASSWORD")


def moderation():
    return connect("moderation-service", "MODERATION_PASSWORD")


def persistent():
    return pika.BasicProperties(delivery_mode=pika.DeliveryMode.Persistent)


def count(connection, queue):
    return connection.channel().queue_declare(queue, passive=True).method.message_count


def waiting_messages():
    """Messages en attente dans la file, ou zéro si elle n'existe pas encore."""
    with moderation() as connection:
        try:
            return count(connection, QUEUE)
        except pika.exceptions.ChannelClosedByBroker:
            return 0


def publish():
    if waiting_messages():
        sys.exit(f"La file {QUEUE} n'est pas vide : essai annulé pour ne pas toucher à ses messages.")
    with moderation() as connection:
        # Redéclarer une file existante avec d'autres réglages serait refusé : si le service
        # l'a créée, ceux d'ici sont donc bien les siens.
        channel = connection.channel()
        channel.exchange_declare(EVENTS, "topic", durable=True)
        channel.exchange_declare(DEAD_LETTERS, "direct", durable=True)
        channel.queue_declare(DEAD_QUEUE, durable=True, arguments={"x-queue-type": "quorum"})
        channel.queue_bind(DEAD_QUEUE, DEAD_LETTERS, DEAD_QUEUE)
        # File d'attente avant nouvel essai : classique, personne ne la lit, le message repart
        # dans la file principale après 5 s.
        channel.queue_declare(RETRY_QUEUE, durable=True, arguments={
            "x-message-ttl": 5000, "x-dead-letter-exchange": "", "x-dead-letter-routing-key": QUEUE})
        channel.queue_declare(QUEUE, durable=True, arguments={
            "x-queue-type": "quorum",
            "x-dead-letter-exchange": DEAD_LETTERS,
            "x-dead-letter-routing-key": DEAD_QUEUE,
        })
        channel.queue_bind(QUEUE, EVENTS, ROUTING_KEY)
    with catalog() as connection:
        channel = connection.channel()
        channel.confirm_delivery()
        for number in range(COUNT):
            channel.basic_publish(EVENTS, ROUTING_KEY, f"message {number:02d}", persistent(), mandatory=True)
    print(f"{COUNT} messages publiés par catalog-service, confirmés par le broker, sans consommateur.")


def consume():
    with moderation() as connection:
        print(f"Après redémarrage : {count(connection, QUEUE)} messages dans {QUEUE}.")
        channel = connection.channel()
        bodies = []
        for _ in range(COUNT):
            method, _, body = channel.basic_get(QUEUE)
            if method is None:
                break
            channel.basic_ack(method.delivery_tag)
            bodies.append(body.decode())
        expected = [f"message {number:02d}" for number in range(COUNT)]
        if bodies != expected:
            sys.exit(f"Messages perdus ou dans le désordre : {bodies}")
        print(f"Lus : {len(bodies)}, de « {bodies[0]} » à « {bodies[-1]} », tous présents et dans l'ordre.")


def dead_letter():
    with catalog() as connection:
        channel = connection.channel()
        channel.confirm_delivery()
        channel.basic_publish(EVENTS, ROUTING_KEY, "message illisible", persistent(), mandatory=True)
    with moderation() as connection:
        channel = connection.channel()
        method, _, _ = channel.basic_get(QUEUE)
        channel.basic_reject(method.delivery_tag, requeue=False)
        time.sleep(1)
        method, properties, body = channel.basic_get(DEAD_QUEUE, auto_ack=True)
        if method is None:
            sys.exit(f"Rien dans {DEAD_QUEUE}.")
        death = properties.headers["x-death"][0]
        print(f"Message refusé retrouvé dans {DEAD_QUEUE} : « {body.decode()} », "
              f"file d'origine {death['queue']}, raison {death['reason']}.")


def retry():
    with moderation() as connection:
        channel = connection.channel()
        channel.confirm_delivery()
        # L'échange sans nom range le message dans la file dont on donne le nom.
        channel.basic_publish("", RETRY_QUEUE, "message à réessayer", persistent(), mandatory=True)
        before = count(connection, QUEUE)
        time.sleep(6)
        method, _, body = channel.basic_get(QUEUE, auto_ack=True)
        if method is None:
            sys.exit(f"Le message n'est pas revenu dans {QUEUE}.")
        print(f"Message déposé dans {RETRY_QUEUE} : {before} message dans {QUEUE} aussitôt après, "
              f"« {body.decode()} » revenu 6 s plus tard.")


def refused(account, label, action):
    """L'action doit être refusée par le broker (403 ACCESS_REFUSED)."""
    with account() as connection:
        try:
            action(connection.channel())
        except pika.exceptions.ChannelClosedByBroker as error:
            print(f"Refusé ({error.reply_code}) : {label}\n    {error.reply_text}")
            return error.reply_code == 403
    print(f"ACCEPTÉ, à tort : {label}")
    return False


def permissions():
    results = [
        refused(catalog, "catalog-service lit la file de moderation-service",
                lambda channel: channel.basic_get(QUEUE)),
        refused(catalog, "catalog-service vide la file de moderation-service",
                lambda channel: channel.queue_purge(QUEUE)),
        refused(moderation, "moderation-service lit la file de catalog-service",
                lambda channel: channel.basic_get("catalog-service.events")),
        refused(moderation, "moderation-service crée une file hors de ses noms",
                lambda channel: channel.queue_declare("another-queue")),
    ]
    if not all(results):
        sys.exit(1)


def cleanup():
    with moderation() as connection:
        channel = connection.channel()
        for queue in (QUEUE, DEAD_QUEUE, RETRY_QUEUE):
            channel.queue_delete(queue)
    print("Files de l'essai supprimées.")


if __name__ == "__main__":
    {
        "publish": publish,
        "consume": consume,
        "dead-letter": dead_letter,
        "retry": retry,
        "permissions": permissions,
        "cleanup": cleanup,
    }[sys.argv[1]]()
