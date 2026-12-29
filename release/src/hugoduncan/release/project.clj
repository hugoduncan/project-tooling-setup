(ns hugoduncan.release.project
  "Shared project settings and Git version for preparation, notes and packaging."
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.java.shell :as shell]
            [clojure.string :as str]))

(defn- nonblank? [s]
  (and (string? s) (not (str/blank? s))))

(defn- readme-settings? [readme]
  (or (nil? readme)
      (and (map? readme)
           (let [opts (:jvm-opts readme [])]
             (and (vector? opts) (every? string? opts))))))

(defn settings [directory]
  (let [{:keys [lib repository description series branch readme license] :as config}
        (merge {:series "0.1" :branch "master"}
               (edn/read-string (slurp (io/file directory "release.edn"))))]
    (doseq [[key valid?]
            [[:lib (and (qualified-symbol? lib)
                        (re-matches #"[\w-][\w.-]*/[\w-][\w.-]*" (str lib)))]
             [:repository (and (string? repository) (re-matches #"[\w-]+/[\w-][\w.-]*" repository))]
             [:description (nonblank? description)]
             [:series (and (string? series) (re-matches #"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)" series))]
             [:branch (nonblank? branch)]
             [:license (every? nonblank? [(:name license) (:url license)])]
             [:readme (readme-settings? readme)]]]
      (when-not valid?
        (throw (ex-info (str "Invalid or missing release.edn setting: " key) {:key key}))))
    config))

(defn git-raw [directory & args]
  (let [{:keys [exit out err]} (apply shell/sh "git" (concat args [:dir directory]))]
    (when-not (zero? exit)
      (throw (ex-info (str "Git failed; inspect local state before retrying: " err)
                      {:exit exit :args args})))
    out))

(defn git [directory & args]
  (str/trim (apply git-raw directory args)))

(defn version [directory {:keys [series]} next?]
  (when-not (= "false" (git directory "rev-parse" "--is-shallow-repository"))
    (throw (ex-info "Version requires complete history" {})))
  (let [n (Long/parseLong (git directory "rev-list" "--count" "HEAD"))]
    (str series "." (if next? (inc n) n))))

(defn append-outputs [file outputs]
  (doseq [[k v] outputs]
    (spit file (str (name k) "=" v "\n") :append true)))
