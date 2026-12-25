-- La sonnette : prévient un téléphone qu'une enveloppe l'attend, pour qu'il n'ait pas à demander chaque minute.
--
-- À passer après partage.sql. Remplacer PROJET par l'identifiant du projet Supabase. Le signal passe par Firebase
-- (Google), envoyé par la fonction « sonner » (serveur/sonner/index.ts) : il dit seulement « il y a du courrier ».

create extension if not exists pg_net with schema extensions;

-- Quel téléphone prévenir pour quelle boîte. Le jeton est donné par Firebase ; il ne dit ni nom ni numéro.
create table prive.sonnette (
    boite text primary key,
    jeton text not null,
    vue timestamptz not null default now()
);
create index sonnette_jeton on prive.sonnette (jeton);
create index sonnette_vue on prive.sonnette (vue);
alter table prive.sonnette enable row level security;
revoke all on prive.sonnette from public, anon, authenticated;

alter table prive.enveloppe add column sonnee boolean not null default false;

-- Le téléphone branche ses boîtes (il en présente les clés) et débranche toutes les autres. Liste vide : plus rien.
create function public.brancher(p_cles text[], p_jeton text) returns integer
language plpgsql security definer set search_path = '' as $$
declare
    siennes text[];
begin
    if p_jeton is null or length(p_jeton) not between 20 and 400 or p_jeton !~ '^[A-Za-z0-9_:-]+$'
        or coalesce(cardinality(p_cles), 0) > 60 then
        raise exception 'jeton ou cles invalides' using errcode = '22023';
    end if;
    select coalesce(array_agg(distinct encode(sha256(convert_to(c, 'UTF8')), 'hex')), '{}') into siennes
        from unnest(p_cles) as c where c ~ '^[0-9a-f]{64}$';
    delete from prive.sonnette where jeton = p_jeton and boite <> all (siennes);
    if (select count(*) from prive.sonnette) >= 100000 then
        raise exception 'plein' using errcode = '53400';
    end if;
    insert into prive.sonnette (boite, jeton) select b, p_jeton from unnest(siennes) as b
        on conflict (boite) do update set jeton = excluded.jeton, vue = now();
    return cardinality(siennes);
end $$;

-- Pour la fonction « sonner » seulement. Chaque enveloppe ne sonne qu'une fois : un appel venu d'ailleurs avec un
-- numéro au hasard ne peut donc rien faire de plus que ce qui était déjà prévu.
create function public.a_sonner(p_id bigint) returns text
language sql security definer set search_path = '' as $$
    with e as (update prive.enveloppe set sonnee = true where id = p_id and not sonnee returning boite)
    select s.jeton from prive.sonnette as s join e on e.boite = s.boite
$$;

create function public.jeton_perdu(p_jeton text) returns void
language sql security definer set search_path = '' as $$
    delete from prive.sonnette where jeton = p_jeton
$$;

revoke all on function public.brancher(text[], text) from public, anon, authenticated;
revoke all on function public.a_sonner(bigint) from public, anon, authenticated;
revoke all on function public.jeton_perdu(text) from public, anon, authenticated;
grant execute on function public.brancher(text[], text) to anon;
grant execute on function public.a_sonner(bigint) to service_role;
grant execute on function public.jeton_perdu(text) to service_role;

-- Une panne de la sonnette ne doit jamais empêcher un dépôt : le téléphone vérifie aussi de lui-même.
create function prive.sonner() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
    if exists (select 1 from prive.sonnette where boite = new.boite) then
        perform net.http_post(
            url := 'https://PROJET.supabase.co/functions/v1/sonner',
            headers := '{"Content-Type": "application/json"}'::jsonb,
            body := jsonb_build_object('id', new.id));
    end if;
    return null;
exception when others then
    return null;
end $$;
revoke all on function prive.sonner() from public, anon, authenticated;
create trigger enveloppe_sonne after insert on prive.enveloppe for each row execute function prive.sonner();

-- Un téléphone se rebranche chaque semaine : au bout de 60 jours sans nouvelle, il est oublié.
select cron.schedule('purge-sonnettes', '25 3 * * *',
    $$delete from prive.sonnette where vue < now() - interval '60 days'$$);
