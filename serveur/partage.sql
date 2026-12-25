-- Serveur du partage de tâches de CO-PILOTE (Supabase, projet « co-pilote-partage »).
--
-- Le serveur est un facteur : il garde des enveloppes chiffrées jusqu'à leur retrait, sans pouvoir les lire.
-- Une boîte est désignée par l'empreinte SHA-256 de sa clé de retrait. Connaître la boîte permet d'y déposer ; seul
-- celui qui a la clé peut relever et effacer. Aucun compte, aucun nom, aucune adresse.
--
-- La table est dans un schéma que l'API n'expose pas ; l'application ne peut appeler que les trois fonctions.

create schema if not exists prive;
revoke all on schema prive from public, anon, authenticated;

create table prive.enveloppe (
    id bigint generated always as identity primary key,
    boite text not null,
    contenu text not null,
    creee timestamptz not null default now()
);
create index enveloppe_boite on prive.enveloppe (boite, id);
create index enveloppe_creee on prive.enveloppe (creee);
alter table prive.enveloppe enable row level security;
revoke all on prive.enveloppe from public, anon, authenticated;

-- Dépose une enveloppe. Refus : format inattendu, boîte pleine (200) ou serveur plein (50 000).
create function public.deposer(p_boite text, p_contenu text) returns boolean
language plpgsql security definer set search_path = '' as $$
begin
    if p_boite is null or p_boite !~ '^[0-9a-f]{64}$' then
        raise exception 'boite invalide' using errcode = '22023';
    end if;
    if p_contenu is null or length(p_contenu) not between 40 and 8000 or p_contenu !~ '^[A-Za-z0-9+/=]+$' then
        raise exception 'contenu invalide' using errcode = '22023';
    end if;
    if (select count(*) from prive.enveloppe where boite = p_boite) >= 200
        or (select count(*) from prive.enveloppe) >= 50000 then
        raise exception 'plein' using errcode = '53400';
    end if;
    insert into prive.enveloppe (boite, contenu) values (p_boite, p_contenu);
    return true;
end $$;

-- Empreintes des clés présentées : 30 clés au plus, 64 caractères hexadécimaux chacune.
create function prive.boites(p_cles text[]) returns text[]
language sql immutable set search_path = '' as $$
    select coalesce(array_agg(encode(sha256(convert_to(c, 'UTF8')), 'hex')), '{}')
    from (select c from unnest(p_cles) as c where c ~ '^[0-9a-f]{64}$' limit 30) as t
$$;

-- Les 50 plus anciennes enveloppes des boîtes dont on présente la clé.
create function public.relever(p_cles text[]) returns table (id bigint, boite text, contenu text)
language sql stable security definer set search_path = '' as $$
    select e.id, e.boite, e.contenu from prive.enveloppe as e
    where e.boite = any (prive.boites(p_cles)) order by e.id limit 50
$$;

-- Efface les enveloppes reçues, dans ses propres boîtes seulement.
create function public.effacer(p_cles text[], p_ids bigint[]) returns integer
language sql security definer set search_path = '' as $$
    with parties as (
        delete from prive.enveloppe as e
        where e.id = any (p_ids) and e.boite = any (prive.boites(p_cles)) returning 1
    )
    select count(*)::integer from parties
$$;

revoke all on function prive.boites(text[]) from public, anon, authenticated;
revoke all on function public.deposer(text, text) from public, anon, authenticated;
revoke all on function public.relever(text[]) from public, anon, authenticated;
revoke all on function public.effacer(text[], bigint[]) from public, anon, authenticated;
grant execute on function public.deposer(text, text) to anon;
grant execute on function public.relever(text[]) to anon;
grant execute on function public.effacer(text[], bigint[]) to anon;

-- Chaque nuit : ce qui n'a pas été retiré en 30 jours est effacé.
create extension if not exists pg_cron;
select cron.schedule('purge-enveloppes', '15 3 * * *',
    $$delete from prive.enveloppe where creee < now() - interval '30 days'$$);
