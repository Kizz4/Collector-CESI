CREATE TABLE category (
    code  varchar(32) PRIMARY KEY,
    label varchar(60) NOT NULL
);

CREATE TABLE article (
    id             uuid PRIMARY KEY,
    seller_id      varchar(64)   NOT NULL,
    seller_name    varchar(100)  NOT NULL,
    title          varchar(120)  NOT NULL,
    description    text          NOT NULL,
    category_code  varchar(32)   NOT NULL REFERENCES category (code),
    price          numeric(7, 2) NOT NULL CHECK (price > 0),
    shipping_cost  numeric(7, 2) NOT NULL CHECK (shipping_cost >= 0),
    status         varchar(20)   NOT NULL CHECK (status IN ('PENDING_SCREENING', 'ONLINE', 'REJECTED', 'NEEDS_REVIEW')),
    revision       integer       NOT NULL CHECK (revision >= 1),
    review_comment varchar(500),
    reviewed_by    varchar(64),
    reviewed_at    timestamptz,
    submitted_at   timestamptz   NOT NULL,
    published_at   timestamptz,
    version        bigint        NOT NULL,
    CHECK ((status = 'ONLINE') = (published_at IS NOT NULL))
);

CREATE INDEX article_catalogue_idx ON article (status, published_at DESC);
CREATE INDEX article_seller_idx ON article (seller_id, submitted_at DESC);

CREATE TABLE article_reason (
    article_id uuid        NOT NULL REFERENCES article (id) ON DELETE CASCADE,
    position   integer     NOT NULL,
    code       varchar(40) NOT NULL,
    PRIMARY KEY (article_id, position)
);

CREATE TABLE photo (
    id         uuid PRIMARY KEY,
    article_id uuid    NOT NULL REFERENCES article (id) ON DELETE CASCADE,
    position   integer NOT NULL,
    content    bytea   NOT NULL,
    size_bytes integer NOT NULL,
    UNIQUE (article_id, position)
);

CREATE TABLE outbox_event (
    id             uuid PRIMARY KEY,
    routing_key    varchar(100) NOT NULL,
    event_type     varchar(100) NOT NULL,
    correlation_id varchar(64)  NOT NULL,
    payload        text         NOT NULL,
    created_at     timestamptz  NOT NULL,
    sent_at        timestamptz
);

CREATE INDEX outbox_event_pending_idx ON outbox_event (created_at) WHERE sent_at IS NULL;
