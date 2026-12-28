-- 시각은 모두 UTC 로 저장한다. 업로드한 파일은 저장소의 키만 둔다.

create table semesters (
    id        bigint      not null auto_increment primary key,
    code      varchar(10) not null,
    starts_on date        not null,
    ends_on   date        not null,
    constraint uk_semesters_code unique (code),
    constraint ck_semesters_period check (starts_on <= ends_on)
);

create table programs (
    id                        bigint      not null auto_increment primary key,
    semester_id               bigint      not null,
    program                   varchar(20) not null,
    label                     varchar(50) not null,
    requires_tutee_evaluation boolean     not null,
    sort_order                int         not null,
    constraint uk_programs_semester_program unique (semester_id, program),
    constraint fk_programs_semester foreign key (semester_id) references semesters (id)
);

create table program_tracks (
    id                      bigint      not null auto_increment primary key,
    program_id              bigint      not null,
    track                   varchar(10) not null,
    min_sessions            int         not null,
    min_minutes_per_session int         not null,
    min_total_minutes       int         not null,
    min_offline_sessions    int         not null,
    constraint uk_program_tracks unique (program_id, track),
    constraint fk_program_tracks_program foreign key (program_id) references programs (id)
);

create table program_checklist_items (
    id         bigint      not null auto_increment primary key,
    program_id bigint      not null,
    item_key   varchar(20) not null,
    label      varchar(50) not null,
    sort_order int         not null,
    constraint uk_program_checklist_items unique (program_id, item_key),
    constraint fk_program_checklist_items_program foreign key (program_id) references programs (id)
);

create table users (
    id            bigint       not null auto_increment primary key,
    login_id      varchar(20)  collate utf8mb4_0900_bin not null,
    password_hash varchar(100) not null,
    name          varchar(50)  not null,
    student_id    varchar(8)   collate utf8mb4_0900_bin not null,
    department    varchar(100) not null,
    grade         int          null,
    created_at    datetime(6)  not null,
    constraint uk_users_login_id unique (login_id),
    constraint uk_users_student_id unique (student_id),
    constraint ck_users_grade check (grade between 1 and 6)
);

-- used_at: 새 토큰으로 교체된 시각, revoked_at: 재사용이 감지돼 폐기된 시각
create table refresh_tokens (
    id         bigint      not null auto_increment primary key,
    user_id    bigint      not null,
    token_hash char(64)    collate utf8mb4_0900_bin not null,
    created_at datetime(6) not null,
    expires_at datetime(6) not null,
    used_at    datetime(6) null,
    revoked_at datetime(6) null,
    constraint uk_refresh_tokens_hash unique (token_hash),
    constraint fk_refresh_tokens_user foreign key (user_id) references users (id)
);

create table teams (
    id                 bigint      not null auto_increment primary key,
    semester_id        bigint      not null,
    program            varchar(20) not null,
    name               varchar(40) not null,
    subject            varchar(40) not null,
    track              varchar(10) not null,
    invite_code        char(6)     collate utf8mb4_0900_bin not null,
    center_team_number int         null,
    created_at         datetime(6) not null,
    constraint uk_teams_invite_code unique (invite_code),
    constraint fk_teams_program foreign key (semester_id, program) references programs (semester_id, program),
    constraint ck_teams_center_number check (center_team_number >= 1)
);

create table team_track_changes (
    id         bigint      not null auto_increment primary key,
    team_id    bigint      not null,
    from_track varchar(10) null,
    to_track   varchar(10) not null,
    changed_at datetime(6) not null,
    constraint fk_team_track_changes_team foreign key (team_id) references teams (id)
);

create table team_checklist (
    id         bigint      not null auto_increment primary key,
    team_id    bigint      not null,
    item_key   varchar(20) not null,
    done       boolean     not null,
    updated_at datetime(6) not null,
    constraint uk_team_checklist unique (team_id, item_key),
    constraint fk_team_checklist_team foreign key (team_id) references teams (id)
);

-- approved_at: 참여 인원과 결석은 회차가 끝나기 전에 승인된 튜티만 센다
create table memberships (
    id          bigint      not null auto_increment primary key,
    team_id     bigint      not null,
    user_id     bigint      not null,
    role        varchar(10) not null,
    status      varchar(10) not null,
    created_at  datetime(6) not null,
    approved_at datetime(6) null,
    constraint uk_memberships_team_user unique (team_id, user_id),
    constraint fk_memberships_team foreign key (team_id) references teams (id),
    constraint fk_memberships_user foreign key (user_id) references users (id),
    constraint ck_memberships_approved check (status <> 'APPROVED' or approved_at is not null)
);

create table favorite_places (
    id         bigint       not null auto_increment primary key,
    user_id    bigint       not null,
    building   varchar(100) not null,
    detail     varchar(100) not null,
    created_at datetime(6)  not null,
    constraint fk_favorite_places_user foreign key (user_id) references users (id)
);

-- active_team_id: 진행 중일 때만 값이 있어 팀당 진행 중 회차를 하나로 막는다
create table sessions (
    id               bigint       not null auto_increment primary key,
    team_id          bigint       not null,
    number           int          not null,
    status           varchar(15)  not null,
    mode             varchar(10)  not null,
    place_building   varchar(100) null,
    place_detail     varchar(100) null,
    online_tool      varchar(50)  null,
    started_at       datetime(6)  not null,
    ended_at         datetime(6)  null,
    duration_minutes int          null,
    attendance_code  char(4)      collate utf8mb4_0900_bin not null,
    active_team_id   bigint       generated always as (case when status = 'IN_PROGRESS' then team_id end) stored,
    constraint uk_sessions_team_number unique (team_id, number),
    constraint uk_sessions_active_team unique (active_team_id),
    constraint fk_sessions_team foreign key (team_id) references teams (id)
);

create table attendances (
    id          bigint      not null auto_increment primary key,
    session_id  bigint      not null,
    user_id     bigint      not null,
    attended_at datetime(6) not null,
    constraint uk_attendances_session_user unique (session_id, user_id),
    constraint fk_attendances_session foreign key (session_id) references sessions (id),
    constraint fk_attendances_user foreign key (user_id) references users (id)
);

-- 회차를 지워도 남아야 하므로 회차는 FK 없이 id 와 당시 번호만 적는다
create table session_corrections (
    id             bigint      not null auto_increment primary key,
    team_id        bigint      not null,
    session_id     bigint      not null,
    session_number int         not null,
    actor_id       bigint      not null,
    type           varchar(30) not null,
    detail         json        null,
    created_at     datetime(6) not null,
    constraint fk_session_corrections_team foreign key (team_id) references teams (id),
    constraint fk_session_corrections_actor foreign key (actor_id) references users (id)
);

create table evidences (
    id           bigint       not null auto_increment primary key,
    session_id   bigint       not null,
    kind         varchar(10)  not null,
    source       varchar(10)  not null,
    object_key   varchar(255) not null,
    content_type varchar(100) not null,
    captured_at  datetime(6)  not null,
    constraint uk_evidences_session_kind unique (session_id, kind),
    constraint fk_evidences_session foreign key (session_id) references sessions (id)
);

-- submitted_evaluations: 제출한 순간의 튜티별 활동평가. 다시 열면 비운다
create table weekly_reports (
    id                    bigint       not null auto_increment primary key,
    session_id            bigint       not null,
    learning_method       varchar(200) not null,
    textbook              varchar(200) not null,
    topic                 varchar(200) not null,
    content               text         not null,
    achievements          text         not null,
    suggestions           text         not null,
    next_plan             text         not null,
    tutor_evaluation      text         not null,
    status                varchar(10)  not null,
    submitted_at          datetime(6)  null,
    submitted_evaluations json         null,
    updated_at            datetime(6)  not null,
    constraint uk_weekly_reports_session unique (session_id),
    constraint fk_weekly_reports_session foreign key (session_id) references sessions (id)
);

-- 튜터가 고친 문장만 저장한다. 행이 없으면 과제 결과로 만든 초안을 쓴다
create table tutee_evaluations (
    id         bigint      not null auto_increment primary key,
    session_id bigint      not null,
    user_id    bigint      not null,
    text       text        not null,
    updated_at datetime(6) not null,
    constraint uk_tutee_evaluations unique (session_id, user_id),
    constraint fk_tutee_evaluations_session foreign key (session_id) references sessions (id),
    constraint fk_tutee_evaluations_user foreign key (user_id) references users (id)
);

create table assignments (
    id              bigint       not null auto_increment primary key,
    team_id         bigint       not null,
    session_id      bigint       null,
    title           varchar(100) not null,
    description     text         not null,
    type            varchar(10)  not null,
    due_at          datetime(6)  not null,
    max_score       int          not null,
    time_limit_ms   int          not null,
    memory_limit_mb int          not null,
    created_at      datetime(6)  not null,
    constraint fk_assignments_team foreign key (team_id) references teams (id),
    constraint fk_assignments_session foreign key (session_id) references sessions (id)
);

create table test_cases (
    id              bigint     not null auto_increment primary key,
    assignment_id   bigint     not null,
    position        int        not null,
    input           mediumtext not null,
    expected_output mediumtext not null,
    hidden          boolean    not null,
    constraint uk_test_cases_position unique (assignment_id, position),
    constraint fk_test_cases_assignment foreign key (assignment_id) references assignments (id)
);

-- graded: 튜터가 점수를 넣었는지. true 면 늦게 온 채점 결과가 score 를 바꾸지 않는다
-- job_id, attempts, queued_at, started_at: 지금 채점 시도의 상태
create table submissions (
    id              bigint      not null auto_increment primary key,
    assignment_id   bigint      not null,
    user_id         bigint      not null,
    submitted_at    datetime(6) not null,
    late            boolean     not null,
    score           int         null,
    graded          boolean     not null default false,
    comment         text        null,
    language        varchar(10) null,
    code            mediumtext  null,
    verdict         varchar(30) null,
    compile_message text        null,
    job_id          char(36)    collate utf8mb4_0900_bin null,
    attempts        int         not null default 0,
    queued_at       datetime(6) null,
    started_at      datetime(6) null,
    judged_at       datetime(6) null,
    constraint uk_submissions_job unique (job_id),
    constraint fk_submissions_assignment foreign key (assignment_id) references assignments (id),
    constraint fk_submissions_user foreign key (user_id) references users (id),
    index ix_submissions_latest (assignment_id, user_id, submitted_at),
    index ix_submissions_verdict (verdict)
);

create table submission_files (
    id            bigint       not null auto_increment primary key,
    submission_id bigint       not null,
    position      int          not null,
    name          varchar(255) not null,
    content_type  varchar(100) not null,
    size_bytes    bigint       not null,
    object_key    varchar(255) not null,
    constraint uk_submission_files_position unique (submission_id, position),
    constraint fk_submission_files_submission foreign key (submission_id) references submissions (id)
);

create table submission_results (
    id            bigint      not null auto_increment primary key,
    submission_id bigint      not null,
    test_case_id  bigint      not null,
    verdict       varchar(30) not null,
    time_ms       int         null,
    memory_kb     int         null,
    actual_output text        null,
    constraint uk_submission_results unique (submission_id, test_case_id),
    constraint fk_submission_results_submission foreign key (submission_id) references submissions (id),
    constraint fk_submission_results_test_case foreign key (test_case_id) references test_cases (id)
);

-- dedupe_key: 같은 내용을 하루에 한 번만 만들기 위한 키(날짜 포함)
create table notifications (
    id         bigint       not null auto_increment primary key,
    user_id    bigint       not null,
    message    varchar(500) not null,
    link       varchar(255) null,
    is_read    boolean      not null default false,
    dedupe_key varchar(150) null,
    created_at datetime(6)  not null,
    constraint uk_notifications_dedupe unique (user_id, dedupe_key),
    constraint fk_notifications_user foreign key (user_id) references users (id),
    index ix_notifications_user_created (user_id, created_at)
);

-- 이수 기준 초기값: 2026-2학기 공고 기준. 다음 학기는 같은 값으로 시작하고 공고가 나오면 고친다
insert into semesters (code, starts_on, ends_on) values
    ('2026-2', '2026-09-01', '2026-12-21'),
    ('2027-1', '2027-03-02', '2027-06-21');

insert into programs (semester_id, program, label, requires_tutee_evaluation, sort_order)
select s.id, p.program, p.label, p.requires_tutee_evaluation, p.sort_order
from semesters s
cross join (
    select 'STUDENT_LEARNING' as program, '재학생학습역량' as label, false as requires_tutee_evaluation, 1 as sort_order
    union all select 'FRESHMAN_SW', '신입생SW역량', true, 2
) p
order by s.id, p.sort_order;

insert into program_tracks (program_id, track, min_sessions, min_minutes_per_session, min_total_minutes, min_offline_sessions)
select p.id, t.track, t.min_sessions, 90, t.min_total_minutes, t.min_offline_sessions
from programs p
cross join (
    select 'CORE' as track, 7 as min_sessions, 630 as min_total_minutes, 6 as min_offline_sessions
    union all select 'PLUS', 10, 900, 8
) t
order by p.id, t.min_sessions;

insert into program_checklist_items (program_id, item_key, label, sort_order)
select p.id, c.item_key, c.label, c.sort_order
from programs p
cross join (
    select 'OT' as item_key, 'OT 참석' as label, 1 as sort_order
    union all select 'MID_SURVEY', '중간 설문 응답', 2
    union all select 'SHOWCASE', '성과공유회 참석', 3
    union all select 'RESULT_REPORT', '결과보고서 제출', 4
) c
order by p.id, c.sort_order;
