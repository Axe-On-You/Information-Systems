// Лабораторная работа №1. Компиляция: typst compile main.typ report.pdf
// Все изображения находятся в каталоге assets; внешних Typst-пакетов нет.
#let student = "Михайлов Петр Сергеевич"
#let group = "P3311"
#let teacher = "Тюрин Иван Николаевич"
#let variant = "33558"

#set document(title: "Отчёт по лабораторной работе №1 — Информационные системы", author: student)
#set page(paper: "a4", margin: (left: 25mm, right: 15mm, top: 20mm, bottom: 20mm))
#set text(font: ("Liberation Serif", "DejaVu Serif"), size: 12pt, lang: "ru")
#set par(justify: true, first-line-indent: 1.25cm, leading: 0.65em)
#set heading(numbering: "1.1")
#show heading: set text(weight: "bold")
#show heading.where(level: 1): set block(above: 16pt, below: 12pt)
#show heading.where(level: 2): set block(above: 12pt, below: 8pt)
#show raw: set text(font: "DejaVu Sans Mono", size: 8.3pt)
#show raw.where(block: true): set block(inset: (left: 7pt, right: 7pt, top: 5pt, bottom: 5pt), fill: rgb("f5f6f8"), breakable: false)
#set figure(supplement: [Рисунок])
#show figure.caption: set text(size: 10pt)

// ===========================================================================
// 1. ТИТУЛЬНЫЙ ЛИСТ
// ===========================================================================
#block(height: 100%, breakable: false)[
  #set par(first-line-indent: 0pt, justify: false, leading: 2pt, spacing: 0pt)
  #align(center)[
    #text(size: 11pt, weight: "bold")[Министерство науки и высшего образования Российской Федерации]
    #linebreak()
    #text(size: 7pt)[ФЕДЕРАЛЬНОЕ ГОСУДАРСТВЕННОЕ АВТОНОМНОЕ ОБРАЗОВАТЕЛЬНОЕ УЧРЕЖДЕНИЕ ВЫСШЕГО ОБРАЗОВАНИЯ]

    #v(2mm)
    #text(size: 14pt, weight: "bold")[«НАЦИОНАЛЬНЫЙ ИССЛЕДОВАТЕЛЬСКИЙ УНИВЕРСИТЕТ ИТМО»]

    #v(10mm)
    #text(size: 12pt, weight: "bold")[Факультет программной инженерии и компьютерной техники]

    #v(10mm)
    #text(size: 12pt, weight: "bold")[Дисциплина: Информационные системы]

    #v(1fr)
    #text(size: 18pt, weight: "bold")[ЛАБОРАТОРНАЯ РАБОТА №1]

    #v(5mm)
    #text(size: 14pt, weight: "bold")[по теме: «Информационная система управления учебными группами»]

    #v(20mm)
    #text(size: 12pt, weight: "bold")[Вариант: #variant]

    #v(20mm)
    #align(right)[
      #text(size: 12pt)[
        Выполнил:#linebreak()
        #student#linebreak()
        Группа: #group

        #v(1em)
        Преподаватель:#linebreak()
        #teacher
      ]
    ]

    #v(1fr)
    #text(size: 12pt)[Санкт-Петербург, 2026]
  ]
]
#pagebreak()
#set page(numbering: "1", number-align: center)
#counter(page).update(2)

// ===========================================================================
// 2. ОГЛАВЛЕНИЕ
// ===========================================================================
#outline(title: [Оглавление], indent: auto, depth: 2)
#pagebreak()

= Текст задания

Вариант №#variant. Задание получено на #link("https://se.ifmo.ru/ru/courses/is")[сайте Университета ИТМО] в разделе дисциплины «Информационные системы».

#include "assignment.typ"

#pagebreak()
= UML-диаграммы разработанного приложения

Серверная часть разделена на пять пакетов. Диаграммы отражают классы, интерфейсы, связи и зависимости пакетов приложения.

== Модель данных

#figure(image("assets/01_model.svg", width: 100%, height: 178mm, fit: "contain"), caption: [Классы модели данных и перечисления])

#text(size: 10pt)[
Знаки `+`, `-`, `#` обозначают public, private и protected. Заполненный ромб показывает композицию; пунктир с пустым треугольником — реализацию интерфейса. Кратности `1`, `0..1`, `0..*` означают один, необязательный один и произвольное число объектов. Конструкторы, getters и setters опущены.
]

#pagebreak()
#set page(paper: "a4", flipped: true, margin: (left: 18mm, right: 15mm, top: 14mm, bottom: 14mm))
== Управление учебными группами

#figure(image("assets/02_study_groups.svg", width: 100%, height: 150mm, fit: "contain"), caption: [Контроллер, бизнес-логика и доступ к данным учебных групп])

#text(size: 10pt)[Показаны все операции интерфейсов. Операции контроллера и повторяющиеся операции классов реализаций опущены. Сплошные стрелки обозначают ссылки на используемые объекты; пунктир с пустым треугольником направлен к реализуемому интерфейсу.]

#pagebreak()
== Администраторы и уведомления SSE

#figure(image("assets/03_person_sse.svg", width: 100%, height: 145mm, fit: "contain"), caption: [Управление администраторами и синхронизация клиентов])

#text(size: 10pt)[`PersonServiceImpl` проверяет связи с группами через `StudyGroupDao` перед удалением администратора. `SseService` хранит SSE-соединения и отправляет событие `update` после фиксации транзакции. Внешние типы Spring показаны серым; операции контроллера Person и повторение операций реализаций опущены.]

#pagebreak()
#set page(paper: "a4", flipped: false, margin: (left: 25mm, right: 15mm, top: 20mm, bottom: 20mm))
== Конфигурация и обработка ошибок

#figure(image("assets/04_config_errors.svg", width: 100%, height: 210mm, fit: "contain"), caption: [Классы конфигурации приложения и обработчик исключений])

#text(size: 10pt)[`AppInitializer` задаёт конфигурации корневого и servlet-контекстов. `JpaConfig` создаёт компоненты подключения и транзакций; `WebConfig` включает Spring MVC и поиск компонентов. `GlobalExceptionHandler` преобразует исключения в HTTP-ответы. Сплошная линия с пустым треугольником обозначает наследование.]

#pagebreak()
== Пакеты серверной части

#figure(image("assets/05_backend_packages.svg", width: 100%, height: 195mm, fit: "contain"), caption: [Пакеты backend и зависимости между ними])

Пунктирная стрелка направлена от зависимого пакета к используемому. Контроллеры используют сервисы и модель, сервисы — репозитории и модель, репозитории — модель. Обратных зависимостей между этими слоями нет. Подписи «scan» и «entity scan» обозначают поиск компонентов и JPA-сущностей по именам пакетов, заданным в конфигурации.

#pagebreak()
== Пакеты клиентской части

#figure(image("assets/06_frontend_packages.svg", width: 100%, height: 185mm, fit: "contain"), caption: [Каталоги ES-модулей frontend и зависимости по импортам])

Клиентская часть написана на React. Компоненты реализованы функциями, поэтому представлены как модули, сгруппированные по каталогам. `App.jsx` подключает компоненты, Redux store и SSE-подписку. `api/axios.js` задаёт HTTP-клиент. Внешние библиотеки на диаграмме опущены.

#pagebreak()
== Пояснения к модели и бизнес-логике

Оба репозитория используют Spring Data JPA. `StudyGroupDao` наследует `JpaRepository` и `JpaSpecificationExecutor`; условия фильтрации задаёт `StudyGroupSpecifications`. Пагинация и сортировка передаются через `PageRequest`, а `Page` содержит строки и общее количество для ответа `data` / `total`.


В диаграммах использованы типы полей из реализации. В частности, у `Coordinates`, `Location` и `Person` есть собственные идентификаторы `Long`, а ряд числовых полей представлен обёртками `Long`, `Integer`, `Double`. Обёртки позволяют проверять обязательность значений при вводе данных.

Связи `StudyGroup.coordinates` и `Person.location` описаны аннотациями `@OneToOne(cascade = ALL, orphanRemoval = true)`. Композиция на диаграмме отражает заданное управление жизненным циклом зависимого объекта. У группы координаты обязательны, а у человека местоположение может отсутствовать. Кратности со стороны владельца описывают владение в модели, а не наличие обратных Java-полей.

Связь `StudyGroup.groupAdmin` имеет тип `@ManyToOne`: у группы может не быть администратора, а один `Person` может использоваться несколькими группами. Удаление такого администратора отменяется в `PersonServiceImpl.delete()` до обращения к удалению в DAO.

Класс `Person` реализует `Comparable<Person>`. Метод `compareTo()` сначала сравнивает имена, затем даты рождения. Именно это сравнение используется специальной операцией поиска групп, у которых администратор меньше заданного.

Специальные операции реализованы в `StudyGroupServiceImpl`. Подсчёты выполняются запросами репозитория, сравнение администраторов — методом `Person.compareTo`. Для перевода сервис блокирует обе группы в порядке возрастания идентификаторов. При отчислении всех студентов или переводе из исходной группы значение `studentsCount` становится `null`: ноль не допускается ограничением `@Positive`, а отсутствие значения разрешено заданием.

В реализации `notifyAfterCommit()` регистрирует callback синхронизации транзакции. Метод `afterCommit()` относится к анонимной реализации `TransactionSynchronization` внутри этого метода и не является методом самого `SseService`. После успешного commit клиентам отправляется SSE-событие, после которого интерфейс загружает актуальные данные.

#pagebreak()
= Исходный код системы

Репозиторий: #link("https://github.com/Axe-On-You/Information-Systems")[github.com/Axe-On-You/Information-Systems].

Pull Request для ревью: #link("https://github.com/Axe-On-You/Information-Systems/pull/1")[Information Systems — Labwork 1, PR №1].

= Выводы по работе

В ходе работы разработано веб-приложение для управления учебными группами. Реализованы создание, просмотр, изменение и удаление групп, работа с администраторами, фильтрация, сортировка и постраничный вывод. Специальные операции вынесены в слой бизнес-логики.

Для серверной части использованы Spring MVC, JPA и EclipseLink, для хранения данных — PostgreSQL. Пользовательский интерфейс реализован на React с Redux Toolkit. Валидация данных и обработка исключений позволяют сообщать пользователю о некорректных значениях и недопустимых действиях. SSE используется для обновления интерфейсов других подключённых клиентов после изменения данных.

Разделение приложения на контроллеры, сервисы, репозитории и модель выделяет ответственность компонентов. Подготовленные UML-диаграммы отражают структуру приложения, связи между сущностями и зависимости пакетов.
